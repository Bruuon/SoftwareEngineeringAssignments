package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Flow;
import java.util.stream.IntStream;

class DashScopeEmbeddingClientTest {
    private final HttpClient http = mock(HttpClient.class);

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

    @Test
    void defaultsToTextEmbeddingV3With512DimensionsAndRejectsBlankKey() {
        var client =
                new DashScopeEmbeddingClient(
                        http, URI.create("https://model.invalid/v1"), "  ", Duration.ofSeconds(2));
        assertFalse(client.configured());
        assertEquals("text-embedding-v3", client.model());
        assertEquals(512, client.dimensions());
        assertThrows(BusinessException.class, () -> client.embed(List.of("测试")));
        verifyNoInteractions(http);
    }

    @Test
    void embedsBatchesAndComputesCosineSimilarity() throws Exception {
        var first = mock(HttpResponse.class);
        var second = mock(HttpResponse.class);
        when(first.statusCode()).thenReturn(200);
        when(second.statusCode()).thenReturn(200);

        String vec = base64Floats(0.6f, 0.8f);
        String firstBody =
                "{\"data\":["
                        + String.join(
                                ",",
                                IntStream.range(0, 10)
                                        .mapToObj(
                                                i ->
                                                        "{\"index\":%d,\"embedding\":\"%s\"}"
                                                                .formatted(i, vec))
                                        .toList())
                        + "]}";
        when(first.body()).thenReturn(firstBody);
        when(second.body())
                .thenReturn("{\"data\":[{\"index\":0,\"embedding\":[0.0,1.0]}]}");
        when(http.send(any(), any())).thenReturn(first, second);

        var client =
                new DashScopeEmbeddingClient(
                        http,
                        URI.create("https://model.invalid/v1"),
                        "unit-key",
                        "text-embedding-v3",
                        2,
                        Duration.ofSeconds(2));
        var inputs = IntStream.range(0, 11).mapToObj(i -> "文本" + i).toList();
        var vectors = client.embed(inputs);

        assertEquals(11, vectors.size());
        assertEquals(0.8, EmbeddingPort.cosineSimilarity(vectors.get(0), vectors.get(10)), 1e-4);
        var captured = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(captured.capture(), any());
        assertEquals("text-embedding-v3", requestBody(captured.getAllValues().get(0)).required("model").asText());
    }
}
