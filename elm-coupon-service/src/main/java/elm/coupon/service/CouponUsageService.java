package elm.coupon.service;

import elm.coupon.model.CouponOption;
import elm.coupon.model.OrderSnapshot;

import java.util.List;
import java.util.Optional;

/** 下单时的红包使用：评估、推荐、核销。用户身份取自 UserContext。 v1 下单即核销，没有锁定态。 */
public interface CouponUsageService {

    /** 当前用户名下所有未使用的券对该订单的评估。 可用的按优惠额降序排在前，不可用的排在后并带原因（置灰展示用），不隐藏。 */
    List<CouponOption> listOptions(OrderSnapshot order);

    /** 优惠额最大的那张可用券；没有可用的返回 empty */
    Optional<CouponOption> recommend(OrderSnapshot order);

    /** 评估指定券码。券不存在 404、不是本人 403、不可用抛 BusinessException（消息即原因）。 */
    CouponOption evaluate(String couponCode, OrderSnapshot order);

    /**
     * 核销。再次评估 → 置为已使用并记录订单 → 写 USE 流水。 靠乐观锁保证同一张券并发核销只成功一次。
     *
     * @return 优惠额（分）
     */
    long use(String couponCode, OrderSnapshot order, Long orderId);

    /** 订单取消时退券（CR-9）：券必须是被该订单核销的，退回未使用并写 RELEASE 流水。 */
    void release(String couponCode, Long orderId);

    /** 退还有效的原订单红包，已过期时返回 false。 */
    boolean releaseAfterRefund(String couponCode, Long orderId);
}
