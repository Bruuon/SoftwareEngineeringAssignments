package elm.coupon.rule;

import elm.coupon.constant.CouponType;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import org.springframework.stereotype.Component;

/**
 * 折扣：达到门槛按折扣率算，向下取整到分，受封顶与商品总额双重约束。
 * 折扣券没有"面额"，faceValue 参数忽略。
 */
@Component
public class DiscountRule implements CouponRule {

    @Override
    public int type() {
        return CouponType.DISCOUNT;
    }

    @Override
    public Evaluation evaluate(CouponTemplate template, long faceValue, OrderSnapshot order) {
        long base = order.getItemsTotal();
        if (base < template.getThreshold()) {
            return RuleSupport.shortBy(template.getThreshold(), base, "");
        }
        // 整数除法天然向下取整：3333 × 20 / 100 = 666，不是 667。让利归用户，误差归平台
        long discount = base * (100 - template.getDiscountRate()) / 100;
        discount = Math.min(discount, template.getMaxDiscount());
        return Evaluation.usable(RuleSupport.cap(discount, base));
    }
}
