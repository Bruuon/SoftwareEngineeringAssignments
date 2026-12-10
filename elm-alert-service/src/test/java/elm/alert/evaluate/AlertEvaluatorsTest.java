package elm.alert.evaluate;

import static org.assertj.core.api.Assertions.assertThat;

import elm.alert.domain.AlertSeverity;
import elm.alert.entity.AlertRule;
import elm.common.metrics.EndpointMetric;

import org.junit.jupiter.api.Test;

import java.util.List;

class AlertEvaluatorsTest {
    private final ErrorRateEvaluator errorRate = new ErrorRateEvaluator();
    private final AvgLatencyEvaluator latency = new AvgLatencyEvaluator();
    private final ErrorCountEvaluator errorCount = new ErrorCountEvaluator();
    private final RequestCountEvaluator requestCount = new RequestCountEvaluator();

    @Test
    void eachEvaluatorDeclaresItsOwnMetadata() {
        assertThat(errorRate.metric()).isEqualTo("ERROR_RATE");
        assertThat(errorRate.displayName()).isEqualTo("错误率");
        assertThat(errorRate.unit()).isEqualTo("%");
        assertThat(latency.metric()).isEqualTo("AVG_LATENCY");
        assertThat(latency.displayName()).isEqualTo("平均响应时间");
        assertThat(latency.unit()).isEqualTo("ms");
        assertThat(errorCount.metric()).isEqualTo("ERROR_COUNT");
        assertThat(errorCount.unit()).isEqualTo("次");
        assertThat(requestCount.metric()).isEqualTo("REQUEST_COUNT");
        assertThat(requestCount.displayName()).isEqualTo("请求数");
    }

    @Test
    void errorRateReportsBreachedEndpointWithReadableMessage() {
        List<AlertFinding> findings =
                errorRate.evaluate(
                        rule("ERROR_RATE", "/api/v1/orders/**", 5.0),
                        List.of(metric("GET", "/api/v1/orders/{id}", 20, 2, 2000, 300)));

        assertThat(findings).hasSize(1);
        AlertFinding finding = findings.get(0);
        assertThat(finding.endpoint()).isEqualTo("GET /api/v1/orders/{id}");
        assertThat(finding.observedValue()).isEqualTo(10.0);
        assertThat(finding.message()).contains("错误率").contains("10.00%").contains("5.00%");
    }

    @Test
    void errorRateTreatsThresholdAsInclusive() {
        List<AlertFinding> findings =
                errorRate.evaluate(
                        rule("ERROR_RATE", "/api/v1/orders/**", 5.0),
                        List.of(metric("GET", "/api/v1/orders/{id}", 20, 1, 200, 20)));

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).observedValue()).isEqualTo(5.0);
    }

    @Test
    void errorRateStaysQuietBelowThreshold() {
        List<AlertFinding> findings =
                errorRate.evaluate(
                        rule("ERROR_RATE", "/api/v1/orders/**", 5.0),
                        List.of(metric("GET", "/api/v1/orders/{id}", 100, 0, 1000, 30)));

        assertThat(findings).isEmpty();
    }

    @Test
    void latencyUsesAverageCostOfWindow() {
        List<AlertFinding> findings =
                latency.evaluate(
                        rule("AVG_LATENCY", "/api/v1/orders/**", 800),
                        List.of(metric("GET", "/api/v1/orders/{id}", 4, 0, 4000, 1500)));

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).observedValue()).isEqualTo(1000.0);
        assertThat(findings.get(0).message()).contains("平均响应时间").contains("1000.00ms");
    }

    @Test
    void errorCountComparesRawErrors() {
        AlertRule rule = rule("ERROR_COUNT", "/api/v1/**", 3);

        assertThat(errorCount.evaluate(rule, List.of(metric("GET", "/api/v1/x", 50, 3, 500, 10))))
                .hasSize(1);
        assertThat(errorCount.evaluate(rule, List.of(metric("GET", "/api/v1/x", 50, 2, 500, 10))))
                .isEmpty();
    }

    @Test
    void requestCountFlagsTrafficSurge() {
        AlertRule rule = rule("REQUEST_COUNT", "/api/v1/**", 100);

        assertThat(requestCount.evaluate(rule, List.of(metric("GET", "/api/v1/x", 120, 0, 600, 9))))
                .hasSize(1);
        assertThat(requestCount.evaluate(rule, List.of(metric("GET", "/api/v1/x", 80, 0, 400, 9))))
                .isEmpty();
    }

    @Test
    void ignoresEndpointsOutsideConfiguredPattern() {
        List<AlertFinding> findings =
                errorRate.evaluate(
                        rule("ERROR_RATE", "/api/v1/shops/**", 1.0),
                        List.of(metric("GET", "/api/v1/orders/{id}", 20, 10, 200, 20)));

        assertThat(findings).isEmpty();
    }

    @Test
    void blankPatternWatchesEveryEndpoint() {
        AlertRule rule = rule("ERROR_RATE", null, 1.0);

        List<AlertFinding> findings =
                errorRate.evaluate(rule, List.of(metric("DELETE", "/api/v1/files/1", 10, 5, 100, 30)));

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).endpoint()).isEqualTo("DELETE /api/v1/files/1");
    }

    @Test
    void skipsEndpointsWithoutTraffic() {
        assertThat(
                        errorRate.evaluate(
                                rule("ERROR_RATE", "/**", 0.0),
                                List.of(metric("GET", "/api/v1/empty", 0, 0, 0, 0))))
                .isEmpty();
        assertThat(
                        latency.evaluate(
                                rule("AVG_LATENCY", "/**", 0.0),
                                List.of(metric("GET", "/api/v1/empty", 0, 0, 0, 0))))
                .isEmpty();
    }

    private static AlertRule rule(String metric, String pattern, double threshold) {
        AlertRule rule = new AlertRule();
        rule.setId(1L);
        rule.setName("下单接口健康度");
        rule.setMetric(metric);
        rule.setEndpointPattern(pattern);
        rule.setThreshold(threshold);
        rule.setWindowSeconds(60);
        rule.setSilenceSeconds(300);
        rule.setSeverity(AlertSeverity.WARNING.name());
        rule.setEnabled(true);
        return rule;
    }

    private static EndpointMetric metric(
            String method, String path, long requests, long errors, long totalCostMs, long maxCostMs) {
        return new EndpointMetric(method, path, requests, errors, totalCostMs, maxCostMs);
    }
}
