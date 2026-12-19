package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.api.client.CouponClient;
import elm.api.client.PointClient;
import elm.api.dto.EscrowOrder;
import elm.api.dto.PointOrderRefund;
import elm.trade.domain.PaymentMethod;
import elm.trade.domain.RefundStatus;
import elm.api.client.ShopClient;
import elm.api.dto.CouponOptionDTO;
import elm.common.ItemType;
import elm.common.OrderStatus;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.event.OrderCreatedEvent;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.domain.PreparedOrder;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.dto.OrderQuery;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.entity.OrderRefund;
import elm.trade.mapper.OrderCompletedOutboxMapper;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.mapper.OrderRefundMapper;
import elm.trade.mq.OrderCreatedPublisher;
import elm.trade.service.CartService;
import elm.trade.service.OrderPendingStore;
import elm.trade.service.OrderService;
import elm.trade.service.StockReservation;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderVO;

import io.seata.spring.annotation.GlobalTransactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderMapper orderMapper;
    private final OrderDetailMapper orderDetailMapper;
    private final ShopClient shopClient;
    private final OrderCheckoutService checkout;
    private final CouponClient couponClient;
    private final OrderReader orderReader;
    private final Clock clock;
    private final elm.api.client.WalletClient walletClient;
    private final OrderRefundMapper refunds;
    private final OrderCompletedOutboxMapper completedOutbox;
    private final PointClient points;
    private final OrderQueryCache orderCache;
    private final MerchantOrderListCache merchantOrderListCache;
    private final OrderCreatedPublisher orderCreatedPublisher;
    private final OrderPendingStore pendingStore;
    private final CartService cartService;
    private final StockReservation stockReservation;

    @Override
    @GlobalTransactional(name = "trade-confirm-order", rollbackFor = Exception.class)
    @Transactional
    public void confirm(Long orderId) {
        UserContext.requireRole(elm.common.UserRole.CUSTOMER, "仅顾客可确认收货");
        Order order = requireOrder(orderId);
        if (!Objects.equals(order.getUserId(), UserContext.getCurrentId())) {
            throw new ForbiddenException("无权确认他人的订单");
        }
        completeDispatched(order);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderVO create(CreateOrderDTO dto) {
        PreparedOrder prepared = checkout.prepare(dto);
        Long userId = UserContext.getCurrentId();
        pendingStore.save(prepared.event(), prepared.shopName());
        try {
            orderCreatedPublisher.publish(prepared.event());
        } catch (RuntimeException publishFailure) {
            log.warn("订单创建消息投递失败，回滚预扣与优惠 orderNo={}", prepared.order().getOrderNo(), publishFailure);
            pendingStore.remove(prepared.order().getId());
            checkout.compensate(prepared);
            throw new BusinessException("下单失败，请稍后重试");
        }
        cartService.clear(dto.getShopId());
        orderCache.invalidateListAfterCommit(userId);
        merchantOrderListCache.invalidateAfterCommit(prepared.order().getShopId());
        return OrderReader.summary(prepared.order(), prepared.shopName());
    }

    @Override
    @GlobalTransactional(name = "trade-cancel-order", rollbackFor = Exception.class)
    @Transactional
    public void cancel(Long orderId, String reason) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            cancelBeforePersist(orderId);
            return;
        }
        if (!Objects.equals(order.getUserId(), UserContext.getCurrentId())) {
            throw new ForbiddenException("无权取消他人的订单");
        }
        if (!Objects.equals(order.getStatus(), OrderStatus.PENDING_DISPATCH)) {
            throw new BusinessException("只有待派送的订单可以取消");
        }
        Order changes = new Order();
        changes.setStatus(OrderStatus.CANCELLED);
        changes.setCancelledAt(LocalDateTime.now(clock));
        changes.setCancelReason(reason == null || reason.isBlank() ? null : reason.trim());
        changeStatus(order, changes);

        List<OrderDetail> details =
                orderDetailMapper.selectList(
                        new LambdaQueryWrapper<OrderDetail>().eq(OrderDetail::getOrderId, orderId));
        for (OrderDetail detail : details) {
            if (Objects.equals(detail.getItemType(), ItemType.DISH)) {
                shopClient.restoreStock(detail.getDishId(), detail.getQuantity());
            }
        }
        // 数据库库存回补之外，Redis 预扣库存也要还回去，否则热库存会越卖越少
        stockReservation.restore(details);
        if (order.getCouponCode() != null && !order.getCouponCode().isEmpty()) {
            couponClient.release(order.getCouponCode(), orderId);
        }
        if (PaymentMethod.usesWallet(order.getPaymentMethod())) {
            walletClient.refundOrderEscrow(new EscrowOrder(order.getOrderNo()));
        }
        if (order.usedPoints()) {
            points.refund(new PointOrderRefund(order.getOrderNo()));
        }
        log.info("已取消订单 {}", order.getOrderNo());
    }

    @Override
    public List<CouponOptionDTO> couponOptions(Long shopId) {
        return checkout.couponOptions(shopId);
    }

    @Override
    public PageResult<OrderVO> pageByUser(OrderQuery query) {
        Long userId = UserContext.getCurrentId();
        return orderCache.readList(userId, query, () -> orderReader.forUser(userId, query));
    }

    @Override
    public PageResult<OrderVO> pageByShop(Long merchantId, Long shopId, OrderQuery query) {
        requireMerchant(merchantId);
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }
        shopClient.assertOwnedBy(shopId, merchantId);
        return merchantOrderListCache.readList(shopId, query, () -> orderReader.forShop(shopId, query));
    }

    @Override
    public OrderDetailVO getDetail(Long orderId) {
        Long userId = UserContext.getCurrentId();
        return orderCache.read(userId, orderId, () -> {
            Order order = orderMapper.selectById(orderId);
            if (order == null) {
                return pendingDetail(orderId, userId);
            }
            if (!Objects.equals(order.getUserId(), userId)) {
                throw new ForbiddenException("无权查看他人的订单");
            }
            return orderReader.withDetails(order);
        });
    }

    @Override
    @Transactional
    public void dispatch(Long merchantId, Long orderId) {
        Order order = merchantOrder(merchantId, orderId);
        if (!Objects.equals(order.getStatus(), OrderStatus.PENDING_DISPATCH)) {
            throw new BusinessException("当前订单状态不是待派送，不可派送");
        }
        Order changes = new Order();
        changes.setStatus(OrderStatus.DISPATCHED);
        changes.setDispatchedAt(LocalDateTime.now(clock));
        changeStatus(order, changes);
    }

    @Override
    @GlobalTransactional(name = "trade-complete-order", rollbackFor = Exception.class)
    @Transactional
    public void complete(Long merchantId, Long orderId) {
        completeDispatched(merchantOrder(merchantId, orderId));
    }

    private Order merchantOrder(Long merchantId, Long orderId) {
        requireMerchant(merchantId);
        if (orderId == null) {
            throw new ParamException("订单ID不能为空");
        }
        Order order = requireOrder(orderId);
        shopClient.assertOwnedBy(order.getShopId(), merchantId);
        return order;
    }

    private void completeDispatched(Order order) {
        if (!Objects.equals(order.getStatus(), OrderStatus.DISPATCHED)) {
            throw new BusinessException("当前订单状态不是已派送，不可完成");
        }
        Order changes = new Order();
        changes.setStatus(OrderStatus.COMPLETED);
        changes.setCompletedAt(LocalDateTime.now(clock));
        changeStatus(order, changes);
        // 条件更新已锁定订单行，退款操作也先锁定同一行。
        OrderRefund refund = refunds.lockByOrderId(order.getId());
        if (refund != null && refund.getStatus() == RefundStatus.REFUNDED) {
            throw new BusinessException("订单已退款");
        }
        if (PaymentMethod.usesWallet(order.getPaymentMethod())
                && (refund == null || !refund.getStatus().reviewing())) {
            walletClient.settleOrderEscrow(new EscrowOrder(order.getOrderNo()));
        }
        completedOutbox.enqueue(order.getOrderNo(), order.getUserId(),
                order.getAmount().movePointRight(2).longValueExact(), changes.getCompletedAt());
    }

    private static void requireMerchant(Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
    }

    private Order requireOrder(Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }
        return order;
    }

    /** 订单还没被消费者写入数据库时取消：标记取消并回补预扣，消费者看到标记后不再落库。 */
    private void cancelBeforePersist(Long orderId) {
        OrderPendingStore.PendingOrder pending = pendingStore.find(orderId);
        if (pending == null) {
            throw new NotFoundException("订单不存在");
        }
        OrderCreatedEvent event = pending.event();
        if (!Objects.equals(event.getUserId(), UserContext.getCurrentId())) {
            throw new ForbiddenException("无权取消他人的订单");
        }
        pendingStore.markCancelled(event.getOrderNo());
        stockReservation.release(event.getReservationId());
        releaseBenefits(OrderAsyncWriter.toOrder(event));
        pendingStore.remove(orderId);
        orderCache.invalidateListAfterCommit(UserContext.getCurrentId());
        merchantOrderListCache.invalidateAfterCommit(event.getShopId());
        log.info("订单 {} 在落库前取消，已回补预扣库存", event.getOrderNo());
    }

    /** 落库前的详情查询走 Redis 快照，避免下单后立即跳详情出现 404。 */
    private OrderDetailVO pendingDetail(Long orderId, Long userId) {
        OrderPendingStore.PendingOrder pending = pendingStore.find(orderId);
        if (pending == null) {
            throw new NotFoundException("订单不存在");
        }
        OrderCreatedEvent event = pending.event();
        if (!Objects.equals(event.getUserId(), userId)) {
            throw new ForbiddenException("无权查看他人的订单");
        }
        OrderDetailVO detail = new OrderDetailVO();
        detail.setId(event.getOrderId());
        detail.setOrderNo(event.getOrderNo());
        detail.setShopId(event.getShopId());
        detail.setShopName(pending.shopName());
        detail.setStatus(event.getStatus());
        detail.setPaymentMethod(event.getPaymentMethod());
        detail.setAmount(event.getAmount());
        detail.setCouponCode(event.getCouponCode());
        detail.setDiscountAmount(event.getDiscountAmount());
        detail.setDeliveryFee(event.getDeliveryFee());
        detail.setPointCount(event.getPointCount());
        detail.setPointDiscountAmount(event.getPointDiscountAmount());
        detail.setPayableAmount(event.getPayableAmount());
        detail.setRemark(event.getRemark());
        detail.setConsignee(event.getConsignee());
        detail.setPhone(event.getPhone());
        detail.setRegion(event.getRegion());
        detail.setAddressDetail(event.getAddressDetail());
        detail.setPaidAt(parseTime(event.getPaidAt()));
        detail.setCreatedAt(parseTime(event.getCreatedAt()));
        List<elm.trade.vo.OrderItemVO> items = new java.util.ArrayList<>();
        for (OrderCreatedEvent.Line line : event.getLines()) {
            elm.trade.vo.OrderItemVO item = new elm.trade.vo.OrderItemVO();
            item.setItemType(line.getItemType());
            item.setDishId(line.getDishId());
            item.setSetmealId(line.getSetmealId());
            item.setItemName(line.getItemName());
            item.setItemImage(line.getItemImage());
            item.setDishFlavor(line.getDishFlavor());
            item.setUnitPrice(line.getUnitPrice());
            item.setQuantity(line.getQuantity());
            item.setAmount(line.getAmount());
            items.add(item);
        }
        detail.setDetails(items);
        return detail;
    }

    private void releaseBenefits(Order order) {
        if (order.getCouponCode() != null && !order.getCouponCode().isEmpty()) {
            couponClient.release(order.getCouponCode(), order.getId());
        }
        if (PaymentMethod.usesWallet(order.getPaymentMethod())) {
            walletClient.refundOrderEscrow(new EscrowOrder(order.getOrderNo()));
        }
        if (order.usedPoints()) {
            points.refund(new PointOrderRefund(order.getOrderNo()));
        }
    }

    private static LocalDateTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private void changeStatus(Order order, Order changes) {
        // 取消和派送只能有一个成功；失败方不再回补库存或退券。
        int updated =
                orderMapper.update(
                        changes,
                        new LambdaQueryWrapper<Order>()
                                .eq(Order::getId, order.getId())
                                .eq(Order::getStatus, order.getStatus()));
        if (updated == 0) {
            throw new BusinessException("订单状态已变化，请刷新后重试");
        }
        orderCache.invalidateAfterCommit(order.getUserId(), order.getId());
        merchantOrderListCache.invalidateAfterCommit(order.getShopId());
    }
}
