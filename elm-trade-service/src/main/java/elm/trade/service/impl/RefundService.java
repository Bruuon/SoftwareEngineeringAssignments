package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.api.client.CouponClient;
import elm.api.client.PointClient;
import elm.api.client.ShopClient;
import elm.api.client.WalletClient;
import elm.api.dto.EscrowOrder;
import elm.api.dto.PointOrderRefund;
import elm.common.OrderStatus;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.domain.PaymentMethod;
import elm.trade.domain.RefundReason;
import elm.trade.domain.RefundStatus;
import elm.trade.dto.RefundQuery;
import elm.trade.entity.Order;
import elm.trade.entity.OrderRefund;
import elm.trade.mapper.OrderMapper;
import elm.trade.mapper.OrderRefundMapper;
import elm.trade.vo.RefundDetailVO;
import elm.trade.vo.RefundDetailVO.RefundSummaryVO;

import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RefundService {
    private static final int MERCHANT_RESPONSE_HOURS = 2;
    private static final int REASON_LIMIT = 300;

    private final OrderMapper orders;
    private final OrderRefundMapper refunds;
    private final OrderReader reader;
    private final ShopClient shops;
    private final WalletClient wallet;
    private final OrderQueryCache orderCache;
    private final MerchantOrderListCache merchantOrderListCache;
    private final RefundListCache refundListCache;
    private final CouponClient coupons;
    private final PointClient points;
    private final Clock clock;

    @Transactional
    public void apply(Long orderId, RefundReason category, String reason) {
        Order order = customerOrder(orderId, true);
        if (!OrderReader.eligibleForRefund(order)) {
            throw new BusinessException("当前订单不可申请退款");
        }
        if (refunds.lockByOrderId(orderId) != null) {
            throw new BusinessException("该订单已有退款记录，请查看进度");
        }
        if (category == null) {
            throw new ParamException("请选择退款原因");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        OrderRefund refund = new OrderRefund();
        refund.setOrderId(orderId);
        refund.setStatus(RefundStatus.MERCHANT_PENDING);
        refund.setCategory(category);
        refund.setCustomerReason(requireReason(reason));
        refund.setAppliedAt(now);
        refund.setMerchantDueAt(now.plusHours(MERCHANT_RESPONSE_HOURS));
        refunds.insert(refund);
        orderCache.invalidateAfterCommit(order.getUserId(), order.getId());
        merchantOrderListCache.invalidateAfterCommit(order.getShopId());
        refundListCache.invalidateAfterCommit();
    }

    @GlobalTransactional(name = "trade-withdraw-refund", rollbackFor = Exception.class)
    @Transactional
    public void withdraw(Long orderId) {
        Order order = customerOrder(orderId, true);
        OrderRefund refund = requireStatus(refunds.lockByOrderId(orderId), RefundStatus.MERCHANT_PENDING);
        refund.setStatus(RefundStatus.WITHDRAWN);
        refund.setWithdrawnAt(LocalDateTime.now(clock));
        settleCompleted(order);
        refunds.updateById(refund);
        orderCache.invalidateAfterCommit(order.getUserId(), order.getId());
        merchantOrderListCache.invalidateAfterCommit(order.getShopId());
        refundListCache.invalidateAfterCommit();
    }

    @Transactional
    public void appeal(Long orderId, String reason) {
        Order order = customerOrder(orderId, true);
        OrderRefund refund = requireStatus(refunds.lockByOrderId(order.getId()), RefundStatus.MERCHANT_REJECTED);
        refund.setStatus(RefundStatus.PLATFORM_PENDING);
        refund.setAppealReason(requireReason(reason));
        refund.setPlatformReceivedAt(LocalDateTime.now(clock));
        refunds.updateById(refund);
        orderCache.invalidateAfterCommit(order.getUserId(), order.getId());
        merchantOrderListCache.invalidateAfterCommit(order.getShopId());
        refundListCache.invalidateAfterCommit();
    }

    @GlobalTransactional(name = "trade-merchant-refund-review", rollbackFor = Exception.class)
    @Transactional
    public void reviewByMerchant(Long orderId, Boolean approved, String reason) {
        Long reviewer = UserContext.requireRole(UserRole.MERCHANT, "仅商家可处理退款");
        Order order = merchantOrder(orderId, reviewer, true);
        OrderRefund refund = requireStatus(refunds.lockByOrderId(orderId), RefundStatus.MERCHANT_PENDING);
        LocalDateTime now = LocalDateTime.now(clock);
        if (!now.isBefore(refund.getMerchantDueAt())) {
            throw new BusinessException("商家处理时间已到，退款将转交平台");
        }
        refund.setMerchantReviewerId(reviewer);
        refund.setMerchantApproved(requireDecision(approved));
        refund.setMerchantReason(requireReason(reason));
        refund.setMerchantReviewedAt(now);
        finishReview(order, refund, approved, RefundStatus.MERCHANT_REJECTED);
    }

    @GlobalTransactional(name = "trade-platform-refund-review", rollbackFor = Exception.class)
    @Transactional
    public void reviewByPlatform(Long orderId, Boolean approved, String reason) {
        Long reviewer = UserContext.requireRole(UserRole.ADMIN, "仅管理员可裁决退款");
        Order order = requireOrder(orderId, true);
        OrderRefund refund = requireStatus(refunds.lockByOrderId(orderId), RefundStatus.PLATFORM_PENDING);
        refund.setPlatformReviewerId(reviewer);
        refund.setPlatformApproved(requireDecision(approved));
        refund.setPlatformReason(requireReason(reason));
        refund.setPlatformReviewedAt(LocalDateTime.now(clock));
        finishReview(order, refund, approved, RefundStatus.PLATFORM_REJECTED);
    }

    private void finishReview(Order order, OrderRefund refund, boolean approved, RefundStatus rejected) {
        if (approved) {
            if (PaymentMethod.usesWallet(order.getPaymentMethod())) {
                wallet.refundAfterSale(new EscrowOrder(order.getOrderNo()));
            }
            if (order.getCouponCode() != null && !order.getCouponCode().isBlank()) {
                refund.setCouponReturned(coupons.releaseAfterRefund(order.getCouponCode(), order.getId()));
            }
            if (order.usedPoints()) {
                points.refund(new PointOrderRefund(order.getOrderNo()));
            }
            refund.setStatus(RefundStatus.REFUNDED);
            refund.setRefundedAt(LocalDateTime.now(clock));
        } else {
            settleCompleted(order);
            refund.setStatus(rejected);
        }
        refunds.updateById(refund);
        orderCache.invalidateAfterCommit(order.getUserId(), order.getId());
        merchantOrderListCache.invalidateAfterCommit(order.getShopId());
        refundListCache.invalidateAfterCommit();
    }

    private void settleCompleted(Order order) {
        if (Objects.equals(order.getStatus(), OrderStatus.COMPLETED)
                && PaymentMethod.usesWallet(order.getPaymentMethod())) {
            wallet.settleOrderEscrow(new EscrowOrder(order.getOrderNo()));
        }
    }

    public void escalateExpired() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<OrderRefund> due = refunds.selectList(new LambdaQueryWrapper<OrderRefund>()
                .select(OrderRefund::getOrderId)
                .eq(OrderRefund::getStatus, RefundStatus.MERCHANT_PENDING)
                .le(OrderRefund::getMerchantDueAt, now));
        for (OrderRefund refund : due) {
            Long orderId = refund.getOrderId();
            int updated = refunds.update(null, new LambdaUpdateWrapper<OrderRefund>()
                    .eq(OrderRefund::getOrderId, orderId)
                    .eq(OrderRefund::getStatus, RefundStatus.MERCHANT_PENDING)
                    .le(OrderRefund::getMerchantDueAt, now)
                    .set(OrderRefund::getStatus, RefundStatus.PLATFORM_PENDING)
                    .set(OrderRefund::getPlatformReceivedAt, now));
            if (updated > 0) {
                Order order = requireOrder(orderId, false);
                orderCache.invalidateAfterCommit(order.getUserId(), orderId);
                merchantOrderListCache.invalidateAfterCommit(order.getShopId());
                refundListCache.invalidateAfterCommit();
            }
        }
    }

    public RefundDetailVO customerDetail(Long orderId) {
        return detail(customerOrder(orderId, false), requireRefund(refunds.selectById(orderId)), false);
    }

    public RefundDetailVO merchantDetail(Long orderId) {
        Long merchant = UserContext.requireRole(UserRole.MERCHANT, "仅商家可查看退款");
        Order order = merchantOrder(orderId, merchant, false);
        OrderRefund refund = requireRefund(refunds.selectById(orderId));
        boolean canReview = refund.getStatus() == RefundStatus.MERCHANT_PENDING
                && LocalDateTime.now(clock).isBefore(refund.getMerchantDueAt());
        return detail(order, refund, canReview);
    }

    public RefundDetailVO platformDetail(Long orderId) {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可查看退款申诉");
        OrderRefund refund = requireRefund(refunds.selectById(orderId));
        if (refund.getPlatformReceivedAt() == null) {
            throw new NotFoundException("该订单尚未进入平台处理");
        }
        return detail(requireOrder(orderId, false), refund, refund.getStatus() == RefundStatus.PLATFORM_PENDING);
    }

    public PageResult<RefundSummaryVO> platformQueue(RefundQuery query) {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可查看退款申诉");
        return refundListCache.readList(query, () -> platformQueuePage(query));
    }

    private PageResult<RefundSummaryVO> platformQueuePage(RefundQuery query) {
        query.normalize();
        LambdaQueryWrapper<OrderRefund> filter = new LambdaQueryWrapper<OrderRefund>()
                .isNotNull(OrderRefund::getPlatformReceivedAt)
                .eq(Boolean.TRUE.equals(query.getPending()), OrderRefund::getStatus, RefundStatus.PLATFORM_PENDING)
                .ne(Boolean.FALSE.equals(query.getPending()), OrderRefund::getStatus, RefundStatus.PLATFORM_PENDING);
        if (query.getOrderNo() != null && !query.getOrderNo().isBlank()) {
            filter.apply("EXISTS (SELECT 1 FROM orders o WHERE o.id = order_refunds.order_id AND o.order_no = {0})",
                    query.getOrderNo().strip());
        }
        if (query.getShopId() != null) {
            filter.apply("EXISTS (SELECT 1 FROM orders o WHERE o.id = order_refunds.order_id AND o.shop_id = {0})",
                    query.getShopId());
        }
        if (Boolean.FALSE.equals(query.getPending())) {
            filter.orderByDesc(OrderRefund::getPlatformReviewedAt, OrderRefund::getOrderId);
        } else {
            filter.orderByAsc(OrderRefund::getPlatformReceivedAt, OrderRefund::getOrderId);
        }
        Page<OrderRefund> page = refunds.selectPage(new Page<>(query.getPage(), query.getPageSize()), filter);
        if (page.getRecords().isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), query.getPage(), query.getPageSize());
        }
        List<Long> orderIds = page.getRecords().stream().map(OrderRefund::getOrderId).toList();
        Map<Long, Order> byId = orders.selectBatchIds(orderIds).stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
        Map<Long, String> shopNames = new HashMap<>();
        List<RefundSummaryVO> rows = page.getRecords().stream().map(refund -> {
            Order order = byId.get(refund.getOrderId());
            String shopName = shopNames.computeIfAbsent(order.getShopId(), reader::shopName);
            return summary(order, refund, shopName);
        }).toList();
        return new PageResult<>(rows, page.getTotal(), query.getPage(), query.getPageSize());
    }

    private RefundDetailVO detail(Order order, OrderRefund refund, boolean canReview) {
        return new RefundDetailVO(summary(order, refund, reader.shopName(order.getShopId())),
                reader.items(order.getId()), refund.getCategory(), refund.getCustomerReason(),
                refund.getAppliedAt(), refund.getMerchantDueAt(), refund.getMerchantApproved(),
                refund.getMerchantReason(), refund.getMerchantReviewedAt(), refund.getAppealReason(),
                refund.getPlatformReceivedAt(), refund.getPlatformApproved(), refund.getPlatformReason(),
                refund.getPlatformReviewedAt(), refund.getRefundedAt(), refund.getCouponReturned(),
                refund.getWithdrawnAt(), canReview);
    }

    private static RefundSummaryVO summary(Order order, OrderRefund refund, String shopName) {
        return new RefundSummaryVO(order.getId(), order.getOrderNo(), order.getShopId(), shopName,
                order.getStatus(), order.getPaymentMethod(), order.getPayableAmount(), refund.getStatus(),
                order.getCreatedAt(), order.getPaidAt(), order.getDispatchedAt(), order.getCompletedAt(),
                refund.getPlatformReceivedAt());
    }

    private Order customerOrder(Long orderId, boolean lock) {
        Long customer = UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可操作自己的退款");
        Order order = requireOrder(orderId, lock);
        if (!Objects.equals(customer, order.getUserId())) {
            throw new ForbiddenException("无权查看或操作该订单退款");
        }
        return order;
    }

    private Order merchantOrder(Long orderId, Long merchant, boolean lock) {
        Order order = requireOrder(orderId, lock);
        shops.assertOwnedBy(order.getShopId(), merchant);
        return order;
    }

    private Order requireOrder(Long orderId, boolean lock) {
        Order order = lock ? orders.lockById(orderId) : orders.selectById(orderId);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }
        return order;
    }

    private static OrderRefund requireRefund(OrderRefund refund) {
        if (refund == null) {
            throw new NotFoundException("退款申请不存在");
        }
        return refund;
    }

    private static OrderRefund requireStatus(OrderRefund refund, RefundStatus status) {
        if (requireRefund(refund).getStatus() != status) {
            throw new BusinessException("退款状态已变化，请刷新进度");
        }
        return refund;
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank() || reason.strip().length() > REASON_LIMIT) {
            throw new ParamException("请填写理由，限 300 字以内");
        }
        return reason.strip();
    }

    private static boolean requireDecision(Boolean approved) {
        if (approved == null) {
            throw new ParamException("请选择处理结果");
        }
        return approved;
    }
}
