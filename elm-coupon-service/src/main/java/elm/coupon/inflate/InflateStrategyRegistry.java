package elm.coupon.inflate;

import org.springframework.stereotype.Component;

import java.util.List;

/** 按模式分发。Spring 收集所有实现，新增模式无需改这里 */
@Component
public class InflateStrategyRegistry {

    private final List<InflateStrategy> strategies;

    public InflateStrategyRegistry(List<InflateStrategy> strategies) {
        this.strategies = strategies;
    }

    /** @throws IllegalStateException 没有实现声明该模式 */
    public InflateStrategy forMode(int mode) {
        for (InflateStrategy strategy : strategies) {
            if (strategy.mode() == mode) {
                return strategy;
            }
        }
        throw new IllegalStateException("没有模式为 " + mode + " 的膨胀策略实现");
    }
}
