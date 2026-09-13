package elm.coupon.rule;

import elm.coupon.model.Evaluation;
import elm.coupon.support.Money;

/** 规则实现共用的小工具，不对外 */
final class RuleSupport {

    private RuleSupport() {
    }

    /** 未达门槛时给用户看的原因 */
    static Evaluation shortBy(long threshold, long base, String prefix) {
        return Evaluation.unusable(prefix + "还差 " + Money.toYuan(threshold - base).toPlainString() + " 元可用");
    }

    /** 优惠永远不超过基数：不能倒找钱 */
    static long cap(long discount, long base) {
        return Math.min(Math.max(discount, 0L), base);
    }
}
