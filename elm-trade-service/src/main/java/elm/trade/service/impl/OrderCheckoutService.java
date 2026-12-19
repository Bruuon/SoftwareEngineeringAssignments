package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;

import elm.api.client.AccountClient;
import elm.api.client.CouponClient;
import elm.api.client.PointClient;
import elm.api.client.ShopClient;
import elm.api.dto.AddressSnapshotDTO;
import elm.api.dto.CouponEvaluationDTO;
import elm.api.dto.CouponOptionDTO;
import elm.api.dto.OrderSnapshotDTO;
import elm.api.dto.PointDeduction;
import elm.api.dto.PointDeductionResult;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.OrderStatus;
import elm.common.UserContext;
import elm.common.event.OrderCreatedEvent;
import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.trade.domain.Checkout;
import elm.trade.domain.PaymentMethod;
import elm.trade.domain.PreparedOrder;
import elm.api.dto.EscrowPayment;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.entity.ShoppingCartItem;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.service.CartService;
import elm.trade.vo.OrderVO;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
public class OrderCheckoutService {

    private static final long ORDER_ID_EPOCH_MS = 1_735_689_600_000L; // 2025-01-01T00:00:00Z
    private static final java.util.concurrent.atomic.AtomicLong LAST_ORDER_ID =
            new java.util.concurrent.atomic.AtomicLong(0L);

    private final OrderMapper orderMapper;
    private final OrderDetailMapper orderDetailMapper;
    private final CartService cartService;
    private final ShopClient shopClient;
    private final AccountClient accountClient;
    private final CouponClient couponClient;
    private final boolean couponEnabled;
    private final java.time.Clock clock;
    private final elm.api.client.WalletClient walletClient;
    private final PointClient points;
    private final elm.trade.service.StockReservation stockReservation;
    private final OrderCompensation compensation;

    public OrderCheckoutService(
            OrderMapper orderMapper,
            OrderDetailMapper orderDetailMapper,
            CartService cartService,
            ShopClient shopClient,
            AccountClient accountClient,
            CouponClient couponClient,
            @Value("${elm.coupon.enabled:true}") boolean couponEnabled,
            elm.api.client.WalletClient walletClient, java.time.Clock clock, PointClient points,
            elm.trade.service.StockReservation stockReservation, OrderCompensation compensation) {
        this.points = points;
        this.clock = clock;
        this.walletClient = walletClient;
        this.orderMapper = orderMapper;
        this.orderDetailMapper = orderDetailMapper;
        this.cartService = cartService;
        this.shopClient = shopClient;
        this.accountClient = accountClient;
        this.couponClient = couponClient;
        this.couponEnabled = couponEnabled;
        this.stockReservation = stockReservation;
        this.compensation = compensation;
    }

    PreparedOrder prepare(CreateOrderDTO dto) {
        PaymentMethod.validate(dto.getPaymentMethod());
        int requestedPoints = dto.getRequestedPoints() == null ? 0 : dto.getRequestedPoints();
        if (requestedPoints < 0) {
            throw new ParamException("抵扣积分不能为负数");
        }
        Long shopId = dto.getShopId();
        if (shopId == null) {
            throw new ParamException("shopId 不能为空，一个订单只能属于一家店铺");
        }
        if (dto.getAddressId() == null) {
            throw new ParamException("addressId 不能为空");
        }

        ShopTradeSnapshotDTO shop = Catalog.requireAvailable(shopClient.shop(shopId));
        AddressSnapshotDTO address = accountClient.address(dto.getAddressId());
        // 只锁本人的本店购物车，防止两个交易实例同时结算同一批条目。
        List<ShoppingCartItem> rows = cartService.lockForCheckout(shopId);
        if (rows == null || rows.isEmpty()) {
            throw new BusinessException("该店铺的购物车为空，不能下单");
        }
        Checkout checkout =
                Checkout.price(shopId, shop, rows, row -> Catalog.findItem(shopClient, row));
        checkout.requireMinimum(shop.getMinOrderAmount());
        String code = dto.getCouponCode();
        CouponEvaluationDTO coupon = null;
        if (couponEnabled && code != null && !code.isBlank()) {
            coupon = couponClient.evaluate(code.trim(), checkout.snapshot());
        }

        Order order = newOrder(dto, address, checkout, coupon);
        String reservationId =
                stockReservation.reserve(order.getOrderNo(), order.getId(), checkout.details());
        try {
            if (requestedPoints > 0 && order.getPayableAmount().signum() > 0) {
                applyPoints(order, requestedPoints);
            }
            if (coupon != null) {
                long used = couponClient.use(coupon.getCode(), checkout.snapshot(), order.getId());
                if (used != coupon.getDiscount()) {
                    throw new BusinessException("红包优惠已变化，请重新下单");
                }
            }
            if (PaymentMethod.usesWallet(order.getPaymentMethod())) {
                if (shop.getMerchantId() == null) {
                    throw new BusinessException("未找到店铺的收款商家");
                }
                walletClient.payOrderEscrow(
                        new EscrowPayment(
                                order.getOrderNo(),
                                order.getUserId(),
                                shop.getMerchantId(),
                                order.getPayableAmount()));
            }
        } catch (RuntimeException failure) {
            // 预扣已经生效，后续任何一步失败都要把库存与优惠退回去
            stockReservation.release(reservationId);
            compensation.releaseBenefits(order);
            throw failure;
        }
        return new PreparedOrder(
                order,
                checkout.details(),
                shop.getShopName(),
                reservationId,
                eventOf(order, checkout.details(), reservationId));
    }

    void compensate(PreparedOrder prepared) {
        compensation.rollback(prepared);
    }

    private Order newOrder(
            CreateOrderDTO dto,
            AddressSnapshotDTO address,
            Checkout checkout,
            CouponEvaluationDTO coupon) {
        Order order = new Order();
        order.setId(nextSafeOrderId());
        order.setPaymentMethod(dto.getPaymentMethod() == null
                ? PaymentMethod.THIRD_PARTY : dto.getPaymentMethod());
        order.setPaidAt(java.time.LocalDateTime.now(clock));
        order.setCreatedAt(java.time.LocalDateTime.now(clock));
        order.setOrderNo(IdWorker.getIdStr());
        order.setUserId(UserContext.getCurrentId());
        order.setShopId(dto.getShopId());
        order.setAddressBookId(dto.getAddressId());
        order.setStatus(OrderStatus.PENDING_DISPATCH);
        order.setAmount(checkout.total());
        order.setDeliveryFee(checkout.deliveryFee());
        BigDecimal discount = BigDecimal.valueOf(coupon == null ? 0L : coupon.getDiscount(), 2);
        order.setDiscountAmount(discount);
        order.setCouponCode(coupon == null ? null : coupon.getCode());
        order.setPointCount(0);
        order.setPointDiscountAmount(BigDecimal.ZERO);
        order.setPayableAmount(checkout.payable(discount));
        order.setRemark(dto.getRemark());
        order.setConsignee(address.getConsignee());
        order.setPhone(address.getPhone());
        order.setRegion(address.getRegion());
        order.setAddressDetail(address.getAddressDetail());
        return order;
    }

    /** 生成落在 JavaScript 安全整数范围（<= 2^53 - 1）内的全局单调递增订单 ID。 */
    static long nextSafeOrderId() {
        long base = Math.max(1L, System.currentTimeMillis() - ORDER_ID_EPOCH_MS) << 12;
        return LAST_ORDER_ID.updateAndGet(prev -> Math.max(base, prev + 1));
    }

    private void applyPoints(Order order, int requestedPoints) {
        long payableCents = order.getPayableAmount().movePointRight(2).longValueExact();
        PointDeductionResult deduction = points.deduct(
                new PointDeduction(order.getOrderNo(), order.getUserId(), payableCents, requestedPoints));
        if (deduction == null || deduction.points() < 0 || deduction.points() > requestedPoints
                || deduction.discountCents() < 0 || deduction.discountCents() > payableCents
                || (deduction.points() == 0) != (deduction.discountCents() == 0)) {
            throw new BusinessException("积分服务返回的抵扣金额无效");
        }
        BigDecimal discount = BigDecimal.valueOf(deduction.discountCents(), 2);
        order.setPointCount(deduction.points());
        order.setPointDiscountAmount(discount);
        order.setPayableAmount(order.getPayableAmount().subtract(discount));
    }

    private OrderCreatedEvent eventOf(
            Order order, List<OrderDetail> details, String reservationId) {
        OrderCreatedEvent event = new OrderCreatedEvent();
        event.setOrderId(order.getId());
        event.setOrderNo(order.getOrderNo());
        event.setUserId(order.getUserId());
        event.setShopId(order.getShopId());
        event.setAddressBookId(order.getAddressBookId());
        event.setStatus(order.getStatus());
        event.setPaymentMethod(order.getPaymentMethod());
        event.setPaidAt(order.getPaidAt() == null ? null : order.getPaidAt().toString());
        event.setCreatedAt(order.getCreatedAt() == null ? null : order.getCreatedAt().toString());
        event.setAmount(order.getAmount());
        event.setCouponCode(order.getCouponCode());
        event.setDiscountAmount(order.getDiscountAmount());
        event.setDeliveryFee(order.getDeliveryFee());
        event.setPointCount(order.getPointCount());
        event.setPointDiscountAmount(order.getPointDiscountAmount());
        event.setPayableAmount(order.getPayableAmount());
        event.setRemark(order.getRemark());
        event.setConsignee(order.getConsignee());
        event.setPhone(order.getPhone());
        event.setRegion(order.getRegion());
        event.setAddressDetail(order.getAddressDetail());
        event.setReservationId(reservationId);
        List<OrderCreatedEvent.Line> lines = new ArrayList<>();
        for (OrderDetail detail : details) {
            OrderCreatedEvent.Line line = new OrderCreatedEvent.Line();
            line.setDishId(detail.getDishId());
            line.setSetmealId(detail.getSetmealId());
            line.setItemType(detail.getItemType());
            line.setItemName(detail.getItemName());
            line.setItemImage(detail.getItemImage());
            line.setDishFlavor(detail.getDishFlavor());
            line.setUnitPrice(detail.getUnitPrice());
            line.setQuantity(detail.getQuantity());
            line.setAmount(detail.getAmount());
            lines.add(line);
        }
        event.setLines(lines);
        return event;
    }

    List<CouponOptionDTO> couponOptions(Long shopId) {
        if (!couponEnabled) {
            return List.of();
        }
        List<ShoppingCartItem> rows = cartService.listByShop(shopId);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        ShopTradeSnapshotDTO shop = shopClient.shop(shopId);
        OrderSnapshotDTO snapshot =
                Checkout.price(shopId, shop, rows, row -> Catalog.findItem(shopClient, row))
                        .snapshot();
        return couponClient.listOptions(snapshot);
    }
}
