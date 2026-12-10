package elm.alert.collect;

import static org.assertj.core.api.Assertions.assertThat;

import elm.common.metrics.EndpointMetric;
import elm.common.metrics.MetricBucket;
import elm.common.metrics.MetricSnapshot;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

class MetricWindowTest {
    /** 2026-12-10T00:00:00Z，便于手算窗口边界。 */
    private static final long NOW = 1_796_860_800L;

    @Test
    void mergesBucketsInsideWindowPerEndpoint() {
        MetricSnapshot snapshot =
                new MetricSnapshot(
                        NOW,
                        10,
                        List.of(
                                bucket(NOW - 50, metric("GET", "/api/v1/orders/{id}", 3, 1, 900, 600)),
                                bucket(NOW - 20, metric("GET", "/api/v1/orders/{id}", 2, 0, 300, 200)),
                                bucket(NOW - 20, metric("POST", "/api/v1/orders", 1, 0, 40, 40)),
                                bucket(NOW - 70, metric("GET", "/api/v1/orders/{id}", 9, 9, 9000, 9000))));

        List<EndpointMetric> window =
                MetricWindow.aggregate(snapshot, 60, Instant.ofEpochSecond(NOW));

        assertThat(window).hasSize(2);
        EndpointMetric orders =
                window.stream()
                        .filter(metric -> metric.path().equals("/api/v1/orders/{id}"))
                        .findFirst()
                        .orElseThrow();
        assertThat(orders.method()).isEqualTo("GET");
        assertThat(orders.requests()).isEqualTo(5);
        assertThat(orders.errors()).isEqualTo(1);
        assertThat(orders.totalCostMs()).isEqualTo(1200);
        assertThat(orders.maxCostMs()).isEqualTo(600);
        EndpointMetric create =
                window.stream()
                        .filter(metric -> metric.method().equals("POST"))
                        .findFirst()
                        .orElseThrow();
        assertThat(create.requests()).isEqualTo(1);
        assertThat(create.errors()).isZero();
    }

    @Test
    void includesBucketStartingExactlyAtWindowEdge() {
        MetricSnapshot snapshot =
                new MetricSnapshot(
                        NOW,
                        10,
                        List.of(
                                bucket(NOW - 60, metric("GET", "/api/v1/shops/{id}", 2, 0, 20, 10)),
                                bucket(NOW - 61, metric("GET", "/api/v1/shops/{id}", 5, 5, 500, 100))));

        List<EndpointMetric> window =
                MetricWindow.aggregate(snapshot, 60, Instant.ofEpochSecond(NOW));

        assertThat(window).hasSize(1);
        assertThat(window.get(0).requests()).isEqualTo(2);
        assertThat(window.get(0).errors()).isZero();
    }

    @Test
    void returnsEmptyWhenSnapshotHasNoBuckets() {
        assertThat(MetricWindow.aggregate(MetricSnapshot.empty(), 60, Instant.ofEpochSecond(NOW)))
                .isEmpty();
    }

    private static MetricBucket bucket(long startEpochSecond, EndpointMetric... endpoints) {
        return new MetricBucket(startEpochSecond, List.of(endpoints));
    }

    private static EndpointMetric metric(
            String method, String path, long requests, long errors, long totalCostMs, long maxCostMs) {
        return new EndpointMetric(method, path, requests, errors, totalCostMs, maxCostMs);
    }
}
