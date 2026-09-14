package elm.coupon.inflate;

import elm.coupon.constant.InflateMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponLogMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 任务模式：完成指定任务得固定增幅，同一任务在同一张券上只能用一次。
 * 任务是否真的完成由前端上报，v1 服务端只管"没重复用"；真实核验（浏览计数、登录天数）留待后续接端口。
 */
@Component
public class TaskInflateStrategy implements InflateStrategy {

    @Autowired
    private CouponLogMapper logMapper;

    public TaskInflateStrategy() {
    }

    public TaskInflateStrategy(CouponLogMapper logMapper) {
        this.logMapper = logMapper;
    }

    @Override
    public int mode() {
        return InflateMode.TASK;
    }

    @Override
    public long increment(CouponTemplate template, Coupon coupon, String taskType) {
        throw new UnsupportedOperationException("待实现");
    }
}
