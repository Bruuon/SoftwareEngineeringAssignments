package elm.coupon.service;

import elm.coupon.entity.Coupon;

/**
 * 发放。两个入口：用户主动领（天天神券）、系统自动发（注册触发）。
 *
 * 用户身份取自 BaseContext；系统发放走 grantTo 明确指定用户。
 */
public interface CouponGrantService {

    /**
     * 当前用户领取一张。requestId 为幂等键，同一 requestId 重放返回同一张券，不重复发。
     *
     * @throws elm.common.exception.BusinessException 库存已空 / 模板未生效 / 达到限领 / 不在有效期
     */
    Coupon claim(Long templateId, String requestId);

    /**
     * 系统向指定用户发放一张。规则与 claim 相同，source 记入流水说明触发来源。
     */
    Coupon grantTo(Long userId, Long templateId, String requestId, String source);
}
