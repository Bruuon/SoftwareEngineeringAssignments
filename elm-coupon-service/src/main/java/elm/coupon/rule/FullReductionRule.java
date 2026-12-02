package elm.coupon.rule;

import elm.coupon.constant.CouponType;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import org.springframework.stereotype.Component;

/** 满减：达到门槛减面额，未达门槛给出"还差 X 元" */
@Component
public class FullReductionRule implements CouponRule {

    @Override
    public int type() {
        return CouponType.FULL_REDUCTION;
    }

    @Override
    public Evaluation evaluate(CouponTemplate template, long faceValue, OrderSnapshot order) {
        long base = order.getItemsTotal();
        if (base < template.getThreshold()) {
            return RuleSupport.shortBy(template.getThreshold(), base, "");
        }
        return Evaluation.usable(RuleSupport.cap(faceValue, base));
    }
}
