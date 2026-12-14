package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.exception.BusinessException;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Flow;
import java.util.stream.IntStream;

class DashScopeEmbeddingClientTest {
    private final HttpClient http = mock(HttpClient.class);

    private DashScopeEmbeddingClient client(String key, SimpleMeterRegistry registry) {
        return new DashScopeEmbeddingClient(
                http,
                URI.create("https://model.invalid/v1"),
                key,
                "text-embedding-v4",
                4,
                Duration.ofSeconds(3),
                new AgentMetrics(registry));
    }

    private static String base64Floats(float... values) {
        ByteBuffer buffer = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float value : values) {
            buffer.putFloat(value);
        }
        return Base64.getEncoder().encodeToString(buffer.array());
    }

    private static JsonNode requestBody(HttpRequest request) throws Exception {
        var subscriber = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
        request.bodyPublisher()
                .orElseThrow()
                .subscribe(
                        new Flow.Subscriber<ByteBuffer>() {
                            @Override
                            public void onSubscribe(Flow.Subscription subscription) {
                                subscriber.onSubscribe(subscription);
                            }

                            @Override
                            public void onNext(ByteBuffer item) {
                                subscriber.onNext(List.of(item));
                            }

                            @Override
                            public void onError(Throwable throwable) {
                                subscriber.onError(throwable);
                            }

                            @Override
                            public void onComplete() {
                                subscriber.onComplete();
                            }
                        });
        return new ObjectMapper().readTree(subscriber.getBody().toCompletableFuture().join());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankKeyDisablesEmbeddingWithoutHttp(String key) {
        var client = client(key, new SimpleMeterRegistry());
        assertFalse(client.configured());
        assertEquals("text-embedding-v4", client.model());
        assertEquals(4, client.dimensions());
        assertThrows(BusinessException.class, () -> client.embed(List.of("测试")));
        verifyNoInteractions(http);
    }

    @Test
    void decodesBase64Float32AndJsonArrayEmbeddingsAndComputesCosineSimilarity() throws Exception {
        var response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        String encoded = base64Floats(0.6f, 0.8f, 0.0f, 0.0f);
        when(response.body())
                .thenReturn(
                        """
                        {"data":[
                          {"index":1,"embedding":[0.0,1.0,0.0,0.0]},
                          {"index":0,"embedding":"%s"}
                        ],"usage":{"prompt_tokens":18,"total_tokens":18}}
                        """
                                .formatted(encoded));
        when(http.send(any(), any())).thenReturn(response);

        var registry = new SimpleMeterRegistry();
        var vectors = client("unit-key", registry).embed(List.of("招牌牛肉饭", "柠檬红茶"));

        assertEquals(2, vectors.size());
        assertEquals(0.6f, vectors.get(0)[0], 1e-5f);
        assertEquals(0.8f, vectors.get(0)[1], 1e-5f);
        assertEquals(1.0f, vectors.get(1)[1], 1e-5f);
        assertEquals(0.8, EmbeddingPort.cosineSimilarity(vectors.get(0), vectors.get(1)), 1e-5);
        assertEquals(0.0, EmbeddingPort.cosineSimilarity(new float[] {0f, 0f}, vectors.get(1)), 1e-6);

        var captured = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(captured.capture(), any());
        HttpRequest req = captured.getValue();
        assertEquals("/v1/embeddings", req.uri().getPath());
        assertEquals("Bearer unit-key", req.headers().firstValue("Authorization").orElseThrow());
        JsonNode body = requestBody(req);
        assertEquals("text-embedding-v4", body.required("model").asText());
        assertEquals(4, body.required("dimensions").asInt());
        assertEquals("base64", body.required("encoding_format").asText());
        assertEquals(2, body.required("input").size());

        assertEquals(
                1,
                registry.get("elm.agent.embedding.calls")
                        .tag("model", "text-embedding-v4")
                        .tag("outcome", "success")
                        .timer()
                        .count());
        assertEquals(
                18.0,
                registry.get("elm.agent.llm.tokens")
                        .tag("model", "text-embedding-v4")
                        .tag("type", "prompt")
                        .counter()
                        .count());
    }

    @Test
    void splitsBatchesLargerThanTenIntoMultipleRequestsAndPreservesInputOrder() throws Exception {
        var firstBatch = mock(HttpResponse.class);
        var secondBatch = mock(HttpResponse.class);
        when(firstBatch.statusCode()).thenReturn(200);
        when(secondBatch.statusCode()).thenReturn(200);

        List<String> firstEntries = new ArrayList<>();
        for (int i = 9; i >= 0; i--) {
            firstEntries.add(
                    "{\"index\":%d,\"embedding\":[%d.0,1.0,0.0,0.0]}".formatted(i, i));
        }
        when(firstBatch.body())
                .thenReturn("{\"data\":[" + String.join(",", firstEntries) + "]}");
        when(secondBatch.body())
                .thenReturn(
                        """
                        {"data":[
                          {"index":2,"embedding":[12.0,1.0,0.0,0.0]},
                          {"index":0,"embedding":[10.0,1.0,0.0,0.0]},
                          {"index":1,"embedding":[11.0,1.0,0.0,0.0]}
                        ]}
                        """);
        when(http.send(any(), any())).thenReturn(firstBatch, secondBatch);

        List<String> inputs =
                IntStream.range(0, 13).mapToObj(i -> "条目-" + i).toList();
        var vectors = client("unit-key", new SimpleMeterRegistry()).embed(inputs);

        assertEquals(13, vectors.size());
        for (int i = 0; i < 13; i++) {
            float expectedFirstComponent = (float) (i / Math.sqrt(i * i + 1.0));
            assertEquals(expectedFirstComponent, vectors.get(i)[0], 1e-4f);
        }
        var captured = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(captured.capture(), any());
        assertEquals(10, requestBody(captured.getAllValues().get(0)).required("input").size());
        assertEquals(3, requestBody(captured.getAllValues().get(1)).required("input").size());
    }

    @Test
    void explainsFreeQuotaExhaustionAndTimeoutErrors() throws Exception {
        var exhausted = mock(HttpResponse.class);
        when(exhausted.statusCode()).thenReturn(403);
        when(exhausted.body()).thenReturn("{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\"}}");
        when(http.send(any(), any()))
                .thenReturn(exhausted)
                .thenThrow(new HttpTimeoutException("embedding timeout"));

        var registry = new SimpleMeterRegistry();
        var client = client("unit-key", registry);
        BusinessException quotaError =
                assertThrows(BusinessException.class, () -> client.embed(List.of("测试1")));
        assertTrue(quotaError.getMessage().contains("免费额度"));

        assertThrows(BusinessException.class, () -> client.embed(List.of("测试2")));
        assertEquals(
                2,
                registry.get("elm.agent.embedding.calls")
                        .tag("outcome", "error")
                        .timer()
                        .count());
    }
}
