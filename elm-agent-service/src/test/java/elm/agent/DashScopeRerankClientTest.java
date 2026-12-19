package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Flow;

class DashScopeRerankClientTest {
    private static final URI ENDPOINT =
            URI.create("https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank");

    @Test
    @SuppressWarnings("unchecked")
    void sendsDashScopeRerankPayloadAndParsesOrderedScores() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body())
                .thenReturn(
                        """
                        {
                          "output": {
                            "results": [
                              {"index": 1, "relevance_score": 0.812},
                              {"index": 2, "relevance_score": 0.421}
                            ]
                          },
                          "usage": {"total_tokens": 135}
                        }
                        """);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);

        var client =
                new DashScopeRerankClient(http, ENDPOINT, "sk-test-rerank", Duration.ofSeconds(10));
        var ranked =
                client.rerank(
                        "想吃点清淡的",
                        List.of("东北大米饭", "番茄鸡蛋面｜清淡鲜香", "麻婆豆腐｜麻辣"),
                        2);

        assertEquals(2, ranked.size());
        assertEquals(1, ranked.get(0).index());
        assertEquals(0.812, ranked.get(0).score(), 1e-6);
        assertEquals(2, ranked.get(1).index());
        assertEquals(0.421, ranked.get(1).score(), 1e-6);

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(captor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest sent = captor.getValue();
        assertEquals(ENDPOINT, sent.uri());
        assertEquals("Bearer sk-test-rerank", sent.headers().firstValue("Authorization").orElse(""));
        var body = AgentJson.parse(readBody(sent));
        assertEquals("qwen3-rerank", body.path("model").asText());
        assertEquals("想吃点清淡的", body.at("/input/query").asText());
        assertEquals(3, body.at("/input/documents").size());
        assertEquals(2, body.at("/parameters/top_n").asInt());
        assertFalse(body.at("/parameters/return_documents").asBoolean(true));
    }

    @Test
    @SuppressWarnings("unchecked")
    void reportsClearMessageWhenFreeTierQuotaExhausted() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(403);
        when(response.body())
                .thenReturn(
                        """
                        {"code":"AllocationQuota.FreeTierOnly","message":"Free tier quota exhausted"}
                        """);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);

        var client =
                new DashScopeRerankClient(http, ENDPOINT, "sk-test-rerank", Duration.ofSeconds(10));
        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> client.rerank("清淡", List.of("番茄鸡蛋面"), 1));
        assertTrue(ex.getMessage().contains("免费额度"));
    }

    @Test
    void rejectsRerankWhenApiKeyMissing() {
        var client =
                new DashScopeRerankClient(
                        mock(HttpClient.class), ENDPOINT, " ", Duration.ofSeconds(5));
        assertFalse(client.configured());
        assertThrows(
                BusinessException.class, () -> client.rerank("清淡", List.of("番茄鸡蛋面"), 1));
    }

    private static String readBody(HttpRequest request) {
        var publisher = request.bodyPublisher().orElseThrow();
        var buffer = new StringBuilder();
        publisher.subscribe(
                new Flow.Subscriber<>() {
                    @Override
                    public void onSubscribe(Flow.Subscription subscription) {
                        subscription.request(Long.MAX_VALUE);
                    }

                    @Override
                    public void onNext(ByteBuffer item) {
                        byte[] bytes = new byte[item.remaining()];
                        item.get(bytes);
                        buffer.append(new String(bytes, StandardCharsets.UTF_8));
                    }

                    @Override
                    public void onError(Throwable throwable) {}

                    @Override
                    public void onComplete() {}
                });
        return buffer.toString();
    }
}
