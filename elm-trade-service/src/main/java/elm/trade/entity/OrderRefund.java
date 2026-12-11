package elm.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import elm.trade.domain.RefundReason;
import elm.trade.domain.RefundStatus;

import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("order_refunds")
public class OrderRefund {
    @TableId(type = IdType.INPUT)
    private Long orderId;
    private RefundStatus status;
    private RefundReason category;
    private String customerReason;
    private LocalDateTime appliedAt;
    private LocalDateTime merchantDueAt;
    private Long merchantReviewerId;
    private Boolean merchantApproved;
    private String merchantReason;
    private LocalDateTime merchantReviewedAt;
    private String appealReason;
    private LocalDateTime platformReceivedAt;
    private Long platformReviewerId;
    private Boolean platformApproved;
    private String platformReason;
    private LocalDateTime platformReviewedAt;
    private LocalDateTime refundedAt;
    private Boolean couponReturned;
    private LocalDateTime withdrawnAt;
}
