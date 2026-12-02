package elm.coupon.model;

import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;

/**
 * 下单页的一个候选红包：券 + 模板 + 对当前订单的评估。
 * 不可用的也要返回并带原因——置灰展示本身就是凑单引导。
 */
public class CouponOption {

    private final Coupon coupon;

    private final CouponTemplate template;

    private final Evaluation evaluation;

    public CouponOption(Coupon coupon, CouponTemplate template, Evaluation evaluation) {
        this.coupon = coupon;
        this.template = template;
        this.evaluation = evaluation;
    }

    public Coupon getCoupon() {
        return coupon;
    }

    public CouponTemplate getTemplate() {
        return template;
    }

    public Evaluation getEvaluation() {
        return evaluation;
    }

    public boolean isUsable() {
        return evaluation.isUsable();
    }

    public long getDiscount() {
        return evaluation.getDiscount();
    }

    public String getReason() {
        return evaluation.getReason();
    }

    public Evaluation.Target getTarget() {
        return evaluation.getTarget();
    }
}
