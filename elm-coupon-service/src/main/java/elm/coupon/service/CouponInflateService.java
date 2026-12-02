package elm.coupon.service;

import elm.coupon.vo.InflateResultVO;

/**
 * 膨胀。服务端在模板配置的随机区间内取增幅，加到当前面额上，不超过上限，永不减少。
 * 每次膨胀会把该券的有效期收紧到"膨胀后有效期"——这是制造紧迫感的核心设计。
 *
 * 幂等：同一 requestId 重放返回同一结果，不再膨胀。
 * 并发：同一张券并发多次请求，靠乐观锁只让一次成功。
 */
public interface CouponInflateService {

    /**
     * @throws elm.common.exception.NotFoundException  券不存在
     * @throws elm.common.exception.ForbiddenException 不是本人的券
     * @throws elm.common.exception.BusinessException  不可膨胀 / 次数用尽 / 已达上限 / 已使用或过期 / 并发冲突
     */
    InflateResultVO inflate(String couponCode, String requestId);

    /**
     * 带任务类型的膨胀。随机模式忽略 taskType；任务模式必填。
     */
    InflateResultVO inflate(String couponCode, String requestId, String taskType);
}
