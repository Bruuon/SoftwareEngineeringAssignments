package elm.coupon.inflate;

import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;

/**
 * 一种膨胀模式决定"这次涨多少"。上限截断、次数、有效期收紧、幂等、并发
 * 这些所有模式都一样的规则不在这里，由 CouponInflateService 统一做。
 * 新增模式 = 新增一个实现并声明 mode()，注册表按 mode 分发。
 */
public interface InflateStrategy {

    /** 对应 InflateMode 常量 */
    int mode();

    /**
     * @param taskType 任务模式必填；随机模式忽略
     * @return 本次增幅（分），必须 > 0
     * @throws elm.common.exception.ParamException    任务模式缺 taskType / 不认识的任务
     * @throws elm.common.exception.BusinessException 该任务在这张券上已用过
     */
    long increment(CouponTemplate template, Coupon coupon, String taskType);
}
