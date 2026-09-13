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
        long base = order.getLines().stream()
                .filter(line -> template.getCategoryId() != null
                        && template.getCategoryId().equals(line.getCategoryId()))
                .mapToLong(OrderSnapshot.Line::getAmount)
                .sum();
        if (base == 0) {
            return Evaluation.unusable("订单中没有该品类的商品");
        }
        if (base < template.getThreshold()) {
            return RuleSupport.shortBy(template.getThreshold(), base, "该品类");
        }
        return Evaluation.usable(RuleSupport.cap(faceValue, base));
    }
}
