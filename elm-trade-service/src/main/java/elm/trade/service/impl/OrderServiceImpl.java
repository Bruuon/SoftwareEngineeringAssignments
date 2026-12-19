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
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.dto.OrderQuery;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.entity.OrderRefund;
import elm.trade.mapper.OrderCompletedOutboxMapper;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.mapper.OrderRefundMapper;
import elm.trade.service.OrderService;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderVO;

import io.seata.spring.annotation.GlobalTransactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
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
    @GlobalTransactional(name = "trade-create-order", rollbackFor = Exception.class)
    @Transactional
    public OrderVO create(CreateOrderDTO dto) {
        OrderVO order = checkout.create(dto);
        orderCache.invalidateListAfterCommit(UserContext.getCurrentId());
        merchantOrderListCache.invalidateAfterCommit(order.getShopId());
        return order;
    }

    @Override
    @GlobalTransactional(name = "trade-cancel-order", rollbackFor = Exception.class)
    @Transactional
    public void cancel(Long orderId, String reason) {
        Order order = requireOrder(orderId);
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
            Order order = requireOrder(orderId);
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
