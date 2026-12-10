package elm.alert.evaluate;

import elm.common.exception.ParamException;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 评估器工厂：按规则里的指标编码选出对应的策略实现。
 *
 * <p>规则存的是字符串，这里是唯一的解析入口；新增指标只要多一个 {@link AlertEvaluator} Bean，
 * 构造时会自动收录（开闭原则）。
 */
@Component
public class AlertEvaluatorFactory {
    private final Map<String, AlertEvaluator> evaluators = new HashMap<>();

    public AlertEvaluatorFactory(List<AlertEvaluator> evaluators) {
        for (AlertEvaluator evaluator : evaluators) {
            this.evaluators.put(normalize(evaluator.metric()), evaluator);
        }
    }

    public AlertEvaluator of(String metric) {
        if (metric == null || metric.isBlank()) {
            throw new ParamException("请指定告警指标");
        }
        AlertEvaluator evaluator = evaluators.get(normalize(metric));
        if (evaluator == null) {
            throw new ParamException("不支持的告警指标：" + metric);
        }
        return evaluator;
    }

    private static String normalize(String metric) {
        return metric == null ? "" : metric.trim().toUpperCase(Locale.ROOT);
    }
}
