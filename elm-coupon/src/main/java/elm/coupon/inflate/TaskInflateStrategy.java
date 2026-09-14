package elm.coupon.inflate;

import elm.coupon.constant.InflateMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.coupon.constant.CouponAction;
import elm.coupon.entity.CouponLog;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.support.TaskRules;

import java.util.Map;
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
        if (taskType == null || taskType.trim().isEmpty()) {
            throw new ParamException("任务模式必须指定 taskType");
        }
        String task = taskType.trim();
        Map<String, Long> rules = TaskRules.parse(template.getInflateTaskRules());
        Long increment = rules.get(task);
        if (increment == null) {
            throw new ParamException("该红包没有配置任务：" + task);
        }
        // 同一任务在同一张券上只能兑现一次：查流水里有没有记过
        int used = logMapper.selectCount(new LambdaQueryWrapper<CouponLog>()
                .eq(CouponLog::getCouponId, coupon.getId())
                .eq(CouponLog::getAction, CouponAction.INFLATE)
                .eq(CouponLog::getTaskType, task));
        if (used > 0) {
            throw new BusinessException("该任务已完成过，不能重复膨胀");
        }
        return increment;
    }
}
