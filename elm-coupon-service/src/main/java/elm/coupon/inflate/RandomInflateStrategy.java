package elm.coupon.inflate;

import elm.coupon.constant.InflateMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.support.RandomSource;
import org.springframework.stereotype.Component;

/** 随机模式：在模板配置的 [下限, 上限] 内取值 */
@Component
public class RandomInflateStrategy implements InflateStrategy {

    private RandomSource random = RandomSource.DEFAULT;

    public void setRandom(RandomSource random) {
        this.random = random;
    }

    @Override
    public int mode() {
        return InflateMode.RANDOM;
    }

    @Override
    public long increment(CouponTemplate template, Coupon coupon, String taskType) {
        return random.nextBetween(template.getInflateMinStep(), template.getInflateMaxStep());
    }
}
