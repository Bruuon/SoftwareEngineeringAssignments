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
import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.trade.domain.Checkout;
import elm.trade.domain.PaymentMethod;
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
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
public class OrderCheckoutService {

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

    public OrderCheckoutService(
            OrderMapper orderMapper,
            OrderDetailMapper orderDetailMapper,
            CartService cartService,
            ShopClient shopClient,
            AccountClient accountClient,
            CouponClient couponClient,
            @Value("${elm.coupon.enabled:true}") boolean couponEnabled,
            elm.api.client.WalletClient walletClient, java.time.Clock clock, PointClient points) {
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
    }

    OrderVO create(CreateOrderDTO dto) {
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

        for (ShoppingCartItem row : rows) {
            if (Objects.equals(row.getItemType(), ItemType.DISH)) {
                shopClient.deductStock(row.getDishId(), row.getQuantity());
            }
        }
        Order order = newOrder(dto, address, checkout, coupon);
        if (requestedPoints > 0 && order.getPayableAmount().signum() > 0) {
            applyPoints(order, requestedPoints);
        }
        orderMapper.insert(order);
        for (OrderDetail detail : checkout.details()) {
            detail.setOrderId(order.getId());
            orderDetailMapper.insert(detail);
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
            walletClient.payOrderEscrow(new EscrowPayment(order.getOrderNo(), order.getUserId(),
                    shop.getMerchantId(), order.getPayableAmount()));
        }
        cartService.clear(shopId);
        log.info("已创建订单，订单号 {}，店铺 {}", order.getOrderNo(), shopId);
        return OrderReader.summary(order, shop.getShopName());
    }

    private Order newOrder(
            CreateOrderDTO dto,
            AddressSnapshotDTO address,
            Checkout checkout,
            CouponEvaluationDTO coupon) {
        Order order = new Order();
        order.setPaymentMethod(dto.getPaymentMethod() == null
                ? PaymentMethod.THIRD_PARTY : dto.getPaymentMethod());
        order.setPaidAt(java.time.LocalDateTime.now(clock));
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
