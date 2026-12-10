package elm.gateway.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
            "elm.auth.secret=0123456789abcdef0123456789abcdef",
            "spring.cloud.nacos.discovery.enabled=false",
            "spring.cloud.discovery.enabled=false"
        })
@AutoConfigureWebTestClient
class ApiMetricsEndpointTest {
    @Autowired
    private ApiAccessMetricsRecorder recorder;

    @Autowired
    private WebTestClient client;

    private WebTestClient web;

    @BeforeEach
    void clearMetrics() {
        recorder.reset();
        web = client.mutate().baseUrl("http://localhost").build();
    }

    @Test
    void exposesCollectedBucketsForAlertService() {
        recorder.record("GET", "/api/v1/orders/42", 200, 30);

        web.get()
                .uri("/internal/api-metrics")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.bucketSeconds")
                .isEqualTo(10)
                .jsonPath("$.buckets[0].endpoints[0].method")
                .isEqualTo("GET")
                .jsonPath("$.buckets[0].endpoints[0].path")
                .isEqualTo("/api/v1/orders/{id}")
                .jsonPath("$.buckets[0].endpoints[0].requests")
                .isEqualTo(1);
    }

    @Test
    void clearsMetricsOnResetRequest() {
        recorder.record("GET", "/api/v1/shops/1", 200, 12);

        web.delete().uri("/internal/api-metrics").exchange().expectStatus().isOk();

        assertThat(recorder.snapshot().buckets()).isEmpty();
    }
}
