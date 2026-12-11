package elm.alert.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.alert.collect.MetricSnapshotStore;
import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertEvaluatorFactory;
import elm.alert.evaluate.AlertFinding;
import elm.alert.evaluate.ErrorRateEvaluator;
import elm.alert.service.AlertRuleService;
import elm.common.metrics.EndpointMetric;
import elm.common.metrics.MetricBucket;
import elm.common.metrics.MetricSnapshot;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

class AlertEngineTest {
    private static final Instant NOW = Instant.parse("2026-12-10T03:00:00Z");

    private final AlertRuleService rules = mock(AlertRuleService.class);
    private final MetricSnapshotStore store = new MetricSnapshotStore();
    private final AlertRaisedPublisher publisher = mock(AlertRaisedPublisher.class);
    private final AlertEngine engine =
            new AlertEngine(
                    rules,
                    store,
                    new AlertEvaluatorFactory(List.of(new ErrorRateEvaluator())),
                    publisher,
                    Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void raisesAnAlertPerBreachedEndpoint() {
        when(rules.enabledRules()).thenReturn(List.of(rule("/api/v1/orders/**", 5.0)));
        store.replace(snapshot(endpoint("/api/v1/orders/{id}", 20, 2)));
        when(publisher.publish(any())).thenReturn(true);

        assertThat(engine.evaluate()).isEqualTo(1);

        verify(publisher)
                .publish(
                        org.mockito.ArgumentMatchers.argThat(
                                finding ->
                                        finding.endpoint().equals("GET /api/v1/orders/{id}")
                                                && finding.observedValue() == 10.0));
    }

    @Test
    void ignoresRulesThatStayBelowThreshold() {
        when(rules.enabledRules()).thenReturn(List.of(rule("/api/v1/orders/**", 5.0)));
        store.replace(snapshot(endpoint("/api/v1/orders/{id}", 100, 0)));

        assertThat(engine.evaluate()).isZero();
        verify(publisher, never()).publish(any());
    }

    @Test
    void countsOnlyFindingsThatSurviveTheCooldown() {
        when(rules.enabledRules()).thenReturn(List.of(rule("/**", 5.0)));
        store.replace(
                snapshot(
                        endpoint("/api/v1/orders/{id}", 20, 2),
                        endpoint("/api/v1/shops/{id}", 10, 3)));
        when(publisher.publish(any())).thenReturn(true, false);

        assertThat(engine.evaluate()).isEqualTo(1);
        verify(publisher, org.mockito.Mockito.times(2)).publish(any());
    }

    private static AlertRule rule(String pattern, double threshold) {
        AlertRule rule = new AlertRule();
        rule.setId(1L);
        rule.setName("接口健康度");
        rule.setMetric("ERROR_RATE");
        rule.setEndpointPattern(pattern);
        rule.setThreshold(threshold);
        rule.setWindowSeconds(60);
        rule.setSilenceSeconds(60);
        rule.setSeverity("WARNING");
        rule.setChannels("LOG");
        rule.setEnabled(true);
        return rule;
    }

    private static MetricSnapshot snapshot(EndpointMetric... endpoints) {
        return new MetricSnapshot(
                NOW.getEpochSecond(),
                10,
                List.of(
                        new MetricBucket(
                                NOW.getEpochSecond() - 10, List.of(endpoints))));
    }

    private static EndpointMetric endpoint(String path, long requests, long errors) {
        return new EndpointMetric("GET", path, requests, errors, requests * 10, 50);
    }
}
