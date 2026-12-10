package elm.gateway.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import elm.common.metrics.EndpointMetric;
import elm.common.metrics.MetricSnapshot;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import reactor.core.publisher.Mono;

import java.time.Instant;

class ApiAccessMetricsFilterTest {
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-10T00:00:00Z"));
    private final ApiAccessMetricsRecorder recorder = new ApiAccessMetricsRecorder(10, 30, clock);
    private final ApiAccessMetricsFilter filter = new ApiAccessMetricsFilter(recorder);

    @Test
    void recordsCompletedApiRequestWithNormalizedPath() {
        filter.filter(exchange(HttpMethod.GET, "/api/v1/orders/9"), chain -> Mono.empty()).block();

        EndpointMetric metric = onlyMetric();
        assertThat(metric.method()).isEqualTo("GET");
        assertThat(metric.path()).isEqualTo("/api/v1/orders/{id}");
        assertThat(metric.requests()).isEqualTo(1);
        assertThat(metric.errors()).isZero();
    }

    @Test
    void countsServerErrors() {
        MockServerWebExchange exchange = exchange(HttpMethod.POST, "/api/v1/orders");
        exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);

        filter.filter(exchange, chain -> Mono.empty()).block();

        assertThat(onlyMetric().errors()).isEqualTo(1);
        assertThat(onlyMetric().errorRatePercent()).isEqualTo(100.0);
    }

    @Test
    void treatsInterruptedRequestWithoutStatusAsFailure() {
        MockServerWebExchange exchange =
                MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/shops/3"));
        exchange.getResponse().setStatusCode(null);

        filter.filter(exchange, chain -> Mono.empty()).block();

        assertThat(onlyMetric().errors()).isEqualTo(1);
    }

    @Test
    void ignoresTrafficOutsideApiPrefix() {
        filter.filter(exchange(HttpMethod.GET, "/actuator/health"), chain -> Mono.empty()).block();
        filter.filter(exchange(HttpMethod.GET, "/internal/api-metrics"), chain -> Mono.empty())
                .block();

        assertThat(recorder.snapshot().buckets()).isEmpty();
    }

    private MockServerWebExchange exchange(HttpMethod method, String path) {
        MockServerWebExchange exchange =
                MockServerWebExchange.from(MockServerHttpRequest.method(method, path));
        exchange.getResponse().setStatusCode(HttpStatus.OK);
        return exchange;
    }

    private EndpointMetric onlyMetric() {
        MetricSnapshot snapshot = recorder.snapshot();
        assertThat(snapshot.buckets()).hasSize(1);
        assertThat(snapshot.buckets().get(0).endpoints()).hasSize(1);
        return snapshot.buckets().get(0).endpoints().get(0);
    }
}
