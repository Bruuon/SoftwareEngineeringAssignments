package elm.alert.evaluate;

import elm.alert.entity.AlertRule;
import elm.common.metrics.EndpointMetric;

import org.springframework.util.AntPathMatcher;
import org.springframework.util.PathMatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 评估器的模板方法骨架：窗口遍历、模式过滤、阈值判定、文案生成都固定在这里，
 * 子类只需要给出"这个指标怎么算"和它自己的元信息。
 *
 * <p>扩展方式：继承本类，在构造器里给出指标编码/名称/单位，实现 {@link #measure(EndpointMetric)}，
 * 注册为 Bean 后工厂会自动收录，不需要改动本类、工厂或引擎。
 */
public abstract class AbstractAlertEvaluator implements AlertEvaluator {

    private static final PathMatcher MATCHER = new AntPathMatcher();

    private final String metric;
    private final String displayName;
    private final String unit;

    protected AbstractAlertEvaluator(String metric, String displayName, String unit) {
        this.metric = metric;
        this.displayName = displayName;
        this.unit = unit;
    }

    @Override
    public final String metric() {
        return metric;
    }

    @Override
    public final String displayName() {
        return displayName;
    }

    @Override
    public final String unit() {
        return unit;
    }

    @Override
    public final List<AlertFinding> evaluate(AlertRule rule, List<EndpointMetric> endpoints) {
        List<AlertFinding> findings = new ArrayList<>();
        for (EndpointMetric endpoint : endpoints) {
            if (!watched(rule, endpoint)) {
                continue;
            }
            double value = measure(endpoint);
            if (!breached(rule, value)) {
                continue;
            }
            findings.add(
                    new AlertFinding(
                            rule, label(endpoint), value, message(rule, endpoint, value)));
        }
        return findings;
    }

    /** 钩子：该接口是否进入本规则的观测范围。没有流量的接口不参与比例类指标计算。 */
    protected boolean watched(AlertRule rule, EndpointMetric endpoint) {
        if (endpoint.requests() <= 0) {
            return false;
        }
        String pattern = rule.getEndpointPattern();
        return pattern == null || pattern.isBlank() || MATCHER.match(pattern, endpoint.path());
    }

    /** 钩子：本指标在本窗口内的取值。 */
    protected abstract double measure(EndpointMetric endpoint);

    /** 钩子：越线判定。默认"达到阈值即告警"，子类可以改成区间或其他口径。 */
    protected boolean breached(AlertRule rule, double value) {
        return value >= rule.getThreshold();
    }

    /** 钩子：告警文案。默认带上接口、窗口、观测值与阈值，子类可按需补充上下文。 */
    protected String message(AlertRule rule, EndpointMetric endpoint, double value) {
        return String.format(
                Locale.ROOT,
                "%s 最近 %d 秒%s为 %.2f%s，达到告警阈值 %.2f%s",
                label(endpoint),
                rule.getWindowSeconds(),
                displayName,
                value,
                unit,
                rule.getThreshold(),
                unit);
    }

    private static String label(EndpointMetric endpoint) {
        return endpoint.method() + " " + endpoint.path();
    }
}
