package elm.alert.evaluate;

import elm.alert.entity.AlertRule;
import elm.common.metrics.EndpointMetric;

import java.util.List;

/**
 * 告警评估器（策略）：一种指标口径对应一个实现。
 *
 * <p>指标编码、展示名与单位都由实现自己声明，工厂只按编码登记——
 * 新增指标只需要新增一个实现类并注册为 Bean，不用改本接口、工厂或引擎。
 */
public interface AlertEvaluator {

    /** 指标编码，规则表 metric 列存这个值，例如 ERROR_RATE。 */
    String metric();

    /** 告警文案里的指标名称，例如"错误率"。 */
    String displayName();

    /** 观测值的单位，例如 "%"。 */
    String unit();

    /** 对窗口内每个接口判断是否越线，只返回需要告警的接口。 */
    List<AlertFinding> evaluate(AlertRule rule, List<EndpointMetric> endpoints);
}
