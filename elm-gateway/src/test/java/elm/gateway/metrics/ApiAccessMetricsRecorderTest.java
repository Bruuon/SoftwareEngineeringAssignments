package elm.gateway.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import elm.common.metrics.EndpointMetric;
import elm.common.metrics.MetricSnapshot;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

class ApiAccessMetricsRecorderTest {
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-10T00:00:00Z"));
    private final ApiAccessMetricsRecorder recorder = new ApiAccessMetricsRecorder(10, 30, clock);

    @Test
    void aggregatesRequestsErrorsAndLatencyPerEndpoint() {
        recorder.record("GET", "/api/v1/orders/1", 200, 120);
        recorder.record("GET", "/api/v1/orders/2", 200, 80);
        recorder.record("GET", "/api/v1/orders/3", 500, 900);
        recorder.record("POST", "/api/v1/orders", 201, 50);

        MetricSnapshot snapshot = recorder.snapshot();

        assertThat(snapshot.bucketSeconds()).isEqualTo(10);
        assertThat(snapshot.collectedAtEpochSecond()).isEqualTo(clock.instant().getEpochSecond());
        assertThat(snapshot.buckets()).hasSize(1);
        EndpointMetric orders = metric(snapshot, "GET", "/api/v1/orders/{id}");
        assertThat(orders.requests()).isEqualTo(3);
        assertThat(orders.errors()).isEqualTo(1);
        assertThat(orders.totalCostMs()).isEqualTo(1100);
        assertThat(orders.maxCostMs()).isEqualTo(900);
        assertThat(orders.errorRatePercent()).isCloseTo(33.33, org.assertj.core.data.Offset.offset(0.01));
        assertThat(orders.averageCostMs()).isCloseTo(366.67, org.assertj.core.data.Offset.offset(0.01));

        EndpointMetric create = metric(snapshot, "POST", "/api/v1/orders");
        assertThat(create.requests()).isEqualTo(1);
        assertThat(create.errors()).isZero();
    }

    @Test
    void splitsTrafficIntoTimeBuckets() {
        recorder.record("GET", "/api/v1/shops/1", 200, 10);
        clock.advance(Duration.ofSeconds(10));
        recorder.record("GET", "/api/v1/shops/2", 500, 20);

        MetricSnapshot snapshot = recorder.snapshot();

        assertThat(snapshot.buckets()).hasSize(2);
        assertThat(snapshot.buckets().get(0).endpoints()).hasSize(1);
        assertThat(snapshot.buckets().get(1).endpoints()).hasSize(1);
        assertThat(snapshot.buckets().get(1).endpoints().get(0).errors()).isEqualTo(1);
    }

    @Test
    void dropsBucketsOlderThanRetention() {
        recorder.record("GET", "/api/v1/shops/1", 200, 10);
        clock.advance(Duration.ofSeconds(40));
        recorder.record("GET", "/api/v1/shops/1", 200, 10);

        MetricSnapshot snapshot = recorder.snapshot();

        assertThat(snapshot.buckets()).hasSize(1);
        assertThat(snapshot.buckets().get(0).startEpochSecond())
                .isEqualTo(clock.instant().getEpochSecond() - 10);
    }

    @Test
    void resetClearsCollectedMetrics() {
        recorder.record("GET", "/api/v1/shops/1", 200, 10);
        recorder.reset();
        assertThat(recorder.snapshot().buckets()).isEmpty();
    }

    private EndpointMetric metric(MetricSnapshot snapshot, String method, String path) {
        return snapshot.buckets().stream()
                .flatMap(bucket -> bucket.endpoints().stream())
                .filter(metric -> metric.method().equals(method) && metric.path().equals(path))
                .findFirst()
                .orElseThrow();
    }
}
