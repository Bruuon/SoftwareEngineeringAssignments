package elm.coupon.rule;

import elm.coupon.constant.CouponType;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import org.springframework.stereotype.Component;

/** 无门槛：直接减面额，不超过商品总额 */
@Component
public class NoThresholdRule implements CouponRule {

    @Override
    public int type() {
        return CouponType.NO_THRESHOLD;
    }

    @Override
    public Evaluation evaluate(CouponTemplate template, long faceValue, OrderSnapshot order) {
        return Evaluation.usable(RuleSupport.cap(faceValue, order.getItemsTotal()));
    }
}
