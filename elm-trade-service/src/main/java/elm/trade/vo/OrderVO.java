package elm.trade.vo;

import elm.trade.domain.RefundStatus;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 订单列表项。不含明细，明细走详情接口。 */
@Data
public class OrderVO {

    private Long id;

    private String orderNo;

    private Long shopId;

    private String shopName;

    /** 见 OrderStatus */
    private Integer status;
    private Integer paymentMethod;
    private RefundStatus refundStatus;
    private boolean canApplyRefund;
    private LocalDateTime paidAt;
    private LocalDateTime dispatchedAt;
    private LocalDateTime completedAt;

    /** 商品总额 */
    private BigDecimal amount;

    private String couponCode;

    /** 红包优惠额 */
    private BigDecimal discountAmount;

    /** 配送费 */
    private BigDecimal deliveryFee;

    private Integer pointCount;
    private BigDecimal pointDiscountAmount;

    /** 应付金额 = 商品总额 - 红包优惠 + 配送费 - 积分抵扣 */
    private BigDecimal payableAmount;

    private String remark;

    private String consignee;

    private String phone;

    private String region;

    private String addressDetail;

    private LocalDateTime createdAt;
}
