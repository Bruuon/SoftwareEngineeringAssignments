package elm.alert.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import elm.common.metrics.MetricSnapshot;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class GatewayMetricsClientTest {
    private final RestTemplate template = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
    private final GatewayMetricsClient client =
            new GatewayMetricsClient(template, "http://gateway:8080");

    @Test
    void readsSnapshotFromInternalEndpoint() {
        server.expect(requestTo("http://gateway:8080/internal/api-metrics"))
                .andRespond(
                        withSuccess(
                                """
                                {"collectedAtEpochSecond":100,"bucketSeconds":10,
                                 "buckets":[{"startEpochSecond":90,"endpoints":[
                                   {"method":"GET","path":"/api/v1/shops","requests":5,
                                    "errors":1,"totalCostMs":500,"maxCostMs":120}]}]}
                                """,
                                MediaType.APPLICATION_JSON));

        MetricSnapshot snapshot = client.fetch();

        assertThat(snapshot.bucketSeconds()).isEqualTo(10);
        assertThat(snapshot.buckets()).hasSize(1);
        assertThat(snapshot.buckets().get(0).endpoints().get(0).path()).isEqualTo("/api/v1/shops");
        server.verify();
    }

    @Test
    void fallsBackToEmptySnapshotWhenGatewayIsDown() {
        server.expect(requestTo("http://gateway:8080/internal/api-metrics"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(client.fetch().isEmpty()).isTrue();
    }
}
