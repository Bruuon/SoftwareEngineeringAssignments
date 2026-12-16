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
        throw new UnsupportedOperationException();
    }

    void compensate(PreparedOrder prepared) {
        throw new UnsupportedOperationException();
    }

    private Order newOrder(
            CreateOrderDTO dto,
            AddressSnapshotDTO address,
            Checkout checkout,
            CouponEvaluationDTO coupon) {
        Order order = new Order();
        order.setId(IdWorker.getId());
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
