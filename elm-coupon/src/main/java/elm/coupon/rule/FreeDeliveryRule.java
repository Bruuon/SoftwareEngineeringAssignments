package elm.coupon.rule;

import elm.coupon.constant.CouponType;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import org.springframework.stereotype.Component;

/**
 * 免配送费（CR-2）：优惠作用于配送费。门槛按商品金额算（"满 20 免运费"），
 * 面额 0 表示配送费全免，否则最多减面额；无论如何不超过本单配送费。
 */
@Component
public class FreeDeliveryRule implements CouponRule {

    @Override
    public int type() {
        return CouponType.FREE_DELIVERY;
    }

    @Override
    public Evaluation evaluate(CouponTemplate template, long faceValue, OrderSnapshot order) {
        throw new UnsupportedOperationException("待实现");
    }
}
