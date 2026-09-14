package elm.coupon.vo;

import elm.coupon.model.CouponOption;
import elm.coupon.support.Money;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 下单页的一个候选红包：券的基本信息 + 对当前订单能否使用、优惠多少、不能用的原因。
 * 金额为元。
 */
@Data
public class CouponOptionVO {

    private String code;

    private String templateName;

    private Integer type;

    private BigDecimal faceValue;

    private BigDecimal threshold;

    private LocalDateTime validTo;

    private boolean usable;

    /** 本单可优惠的金额，不可用时为 0 */
    private BigDecimal discount;

    /** 不可用的原因，可用时为 null */
    private String reason;

    /** 优惠作用于哪一项：ITEMS 商品金额 / DELIVERY 配送费。前端据此把折扣画在对应那一行 */
    private String target;

    public static CouponOptionVO from(CouponOption option) {
        CouponOptionVO vo = new CouponOptionVO();
        vo.setCode(option.getCoupon().getCode());
        vo.setTemplateName(option.getTemplate().getName());
        vo.setType(option.getTemplate().getType());
        vo.setFaceValue(Money.toYuan(option.getCoupon().getFaceValue()));
        vo.setThreshold(Money.toYuan(option.getTemplate().getThreshold() == null ? 0L : option.getTemplate().getThreshold()));
        vo.setValidTo(option.getCoupon().getValidTo());
        vo.setUsable(option.isUsable());
        vo.setDiscount(Money.toYuan(option.getDiscount()));
        vo.setReason(option.getReason());
        vo.setTarget(option.getTarget().name());
        return vo;
    }
}
