package elm.coupon.service;

import elm.coupon.dto.CreateTemplateDTO;
import elm.coupon.entity.CouponTemplate;

import java.util.List;

/**
 * 模板管理。运营自助配置，不需要改代码。
 * 状态机：草稿 → 生效中 ⇄ 已暂停 → 已结束。
 */
public interface CouponTemplateService {

    /** 新建模板，初始为草稿。校验规则见实现 */
    CouponTemplate create(CreateTemplateDTO dto);

    CouponTemplate getById(Long id);

    /** 运营列表，status 为空则全部；新建在前 */
    List<CouponTemplate> list(Integer status);

    /** 顾客领券中心：生效中且有余量的模板 */
    List<CouponTemplate> listClaimable();

    /** 草稿 / 已暂停 → 生效中 */
    void activate(Long id);

    /** 生效中 → 已暂停。运营的一键止血，立即停止发放，已发出的券不受影响 */
    void pause(Long id);

    /** 任意状态 → 已结束。不可逆 */
    void end(Long id);
}
