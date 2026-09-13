package elm.coupon.rule;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 按类型分发到对应的 CouponRule。Spring 收集所有实现自动注册，新增类型无需改这里。
 */
@Component
public class CouponRuleRegistry {

    private final List<CouponRule> rules;

    public CouponRuleRegistry(List<CouponRule> rules) {
        this.rules = rules;
    }

    /** @throws IllegalStateException 没有任何实现声明该类型 */
    public CouponRule forType(int type) {
        for (CouponRule rule : rules) {
            if (rule.type() == type) {
                return rule;
            }
        }
        // 静默返回"不优惠"会把配置错误藏起来，直到用户投诉；宁可炸在这里
        throw new IllegalStateException("没有类型为 " + type + " 的红包规则实现");
    }
}
