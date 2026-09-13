package elm.coupon.rule;

import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;

/**
 * 一种红包类型的优惠算法。
 *
 * 新增类型 = 新增一个实现类并声明 type()，注册表按 type 分发，老类型的代码一行不动。
 * 实现必须是纯函数：只看模板规则、当前面额、订单快照，不查库、不改状态。
 *
 * 状态、有效期、店铺范围这些"所有类型都一样"的检查不在这里，由 CouponUsageService 统一做。
 */
public interface CouponRule {

    /** 对应 CouponType 常量 */
    int type();

    /**
     * @param template  模板规则（门槛、折扣率、封顶、分类）
     * @param faceValue 当前面额（分），膨胀后可能与模板不同
     * @param order     订单快照
     */
    Evaluation evaluate(CouponTemplate template, long faceValue, OrderSnapshot order);
}
