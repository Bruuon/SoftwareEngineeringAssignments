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
        throw new UnsupportedOperationException("待实现");
    }
}
