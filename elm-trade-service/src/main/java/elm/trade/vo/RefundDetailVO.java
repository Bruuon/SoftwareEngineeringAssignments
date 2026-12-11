package elm.trade.vo;

import elm.trade.domain.RefundReason;
import elm.trade.domain.RefundStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record RefundDetailVO(
        RefundSummaryVO order,
        List<OrderItemVO> items,
        RefundReason category,
        String customerReason,
        LocalDateTime appliedAt,
        LocalDateTime merchantDueAt,
        Boolean merchantApproved,
        String merchantReason,
        LocalDateTime merchantReviewedAt,
        String appealReason,
        LocalDateTime platformReceivedAt,
        Boolean platformApproved,
        String platformReason,
        LocalDateTime platformReviewedAt,
        LocalDateTime refundedAt,
        Boolean couponReturned,
        LocalDateTime withdrawnAt,
        boolean canReview) {

    public record RefundSummaryVO(
            Long orderId,
            String orderNo,
            Long shopId,
            String shopName,
            Integer orderStatus,
            Integer paymentMethod,
            BigDecimal amount,
            RefundStatus refundStatus,
            LocalDateTime createdAt,
            LocalDateTime paidAt,
            LocalDateTime dispatchedAt,
            LocalDateTime completedAt,
            LocalDateTime platformReceivedAt) {}
}
