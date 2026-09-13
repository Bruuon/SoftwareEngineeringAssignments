package elm.coupon.rule;

import elm.coupon.constant.CouponType;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import org.springframework.stereotype.Component;

/** 折扣：达到门槛按折扣率算，向下取整到分，受封顶与商品总额双重约束 */
@Component
public class DiscountRule implements CouponRule {

    @Override
    public int type() {
        return CouponType.DISCOUNT;
    }

    @Override
    public Evaluation evaluate(CouponTemplate template, long faceValue, OrderSnapshot order) {
        throw new UnsupportedOperationException("待实现");
    }
}
