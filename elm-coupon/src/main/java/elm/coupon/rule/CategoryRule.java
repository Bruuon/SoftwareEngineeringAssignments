package elm.coupon.rule;

import elm.coupon.constant.CouponType;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import org.springframework.stereotype.Component;

/** 品类：只以指定分类的商品行合计作为基数，规则同满减 */
@Component
public class CategoryRule implements CouponRule {

    @Override
    public int type() {
        return CouponType.CATEGORY;
    }

    @Override
    public Evaluation evaluate(CouponTemplate template, long faceValue, OrderSnapshot order) {
        throw new UnsupportedOperationException("待实现");
    }
}
