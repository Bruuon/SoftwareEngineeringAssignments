package elm.alert.engine;

import elm.alert.collect.MetricSnapshotStore;
import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertEvaluatorFactory;
import elm.alert.evaluate.AlertFinding;
import elm.alert.service.AlertRuleService;
import elm.alert.collect.MetricWindow;
import elm.common.metrics.EndpointMetric;
import elm.common.metrics.MetricSnapshot;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * 评估引擎：取启用的规则，按各自的窗口裁剪网关指标，交给对应指标的评估器判定。
 *
 * <p>指标口径由 {@link AlertEvaluatorFactory} 选策略，引擎本身不认具体指标——
 * 以后加新指标不需要改这里。
 */
@Component
@RequiredArgsConstructor
public class AlertEngine {
    private final AlertRuleService rules;
    private final MetricSnapshotStore store;
    private final AlertEvaluatorFactory evaluators;
    private final AlertRaisedPublisher publisher;
    private final Clock clock;

    /** @return 本轮新产生的告警条数 */
    public int evaluate() {
        MetricSnapshot snapshot = store.snapshot();
        Instant now = clock.instant();
        int raised = 0;
        for (AlertRule rule : rules.enabledRules()) {
            List<EndpointMetric> endpoints =
                    MetricWindow.aggregate(snapshot, rule.getWindowSeconds(), now);
            List<AlertFinding> findings = evaluators.of(rule.getMetric()).evaluate(rule, endpoints);
            for (AlertFinding finding : findings) {
                if (publisher.publish(finding)) {
                    raised++;
                }
            }
        }
        return raised;
    }
}
