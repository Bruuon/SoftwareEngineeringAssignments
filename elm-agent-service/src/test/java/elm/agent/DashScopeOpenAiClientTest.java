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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Flow;

class DashScopeOpenAiClientTest extends ToolFixtures {
    final HttpClient http = mock(HttpClient.class);

    DashScopeOpenAiClient client(String key) {
        return new DashScopeOpenAiClient(
                http, URI.create("https://model.invalid/v1"), key, Duration.ofSeconds(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankKeyDisablesInferenceWithoutHttp(String key) {
        var client = client(key);
        assertFalse(client.configured());
        assertEquals("qwen4-max", client.model());
        assertThrows(BusinessException.class, () -> client.complete(List.of(), List.of()));
        verifyNoInteractions(http);
    }

    @Test
    void sendsBearerModelMessagesAndFunctionSchemaAndDecodesToolCalls() throws Exception {
        var response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body())
                .thenReturn(
                        """
{"choices":[{"message":{"role":"assistant","tool_calls":[{"id":"call-1",
 "type":"function","function":{"name":"inspect_current_cart","arguments":"{}"}}]}}]}
""");
        when(http.send(any(), any())).thenReturn(response);
        AgentTool tool = mock(AgentTool.class);
        when(tool.name()).thenReturn("inspect_current_cart");
        when(tool.description()).thenReturn("查看购物车");
        when(tool.parametersSchema()).thenReturn(Map.of("type", "object"));
        var messages = List.of(json("{\"role\":\"system\",\"content\":\"点餐助手\"}"));
        var reply = client("unit-test-key").complete(messages, List.of(tool));
        assertEquals("call-1", reply.at("/tool_calls/0/id").asText());
        var captured = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(captured.capture(), any());
        var request = captured.getValue();
        assertEquals("POST", request.method());
        assertEquals("/v1/chat/completions", request.uri().getPath());
        assertEquals(
                "Bearer unit-test-key",
                request.headers().firstValue("Authorization").orElseThrow());
        assertEquals(Duration.ofSeconds(2), request.timeout().orElseThrow());
        var subscriber = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
        request.bodyPublisher()
                .orElseThrow()
                .subscribe(
                        new Flow.Subscriber<ByteBuffer>() {
                            public void onSubscribe(Flow.Subscription subscription) {
                                subscriber.onSubscribe(subscription);
                            }

                            public void onNext(ByteBuffer bytes) {
                                subscriber.onNext(List.of(bytes));
                            }

                            public void onError(Throwable error) {
                                subscriber.onError(error);
                            }

                            public void onComplete() {
                                subscriber.onComplete();
                            }
                        });
        JsonNode body =
                new ObjectMapper().readTree(subscriber.getBody().toCompletableFuture().join());
        assertEquals("qwen4-max", body.required("model").asText());
        assertEquals(messages.get(0), body.at("/messages/0"));
        assertEquals("inspect_current_cart", body.at("/tools/0/function/name").asText());
        assertEquals("object", body.at("/tools/0/function/parameters/type").asText());
    }

    @Test
    void explainsExhaustedFreeQuotaWithoutTryingAnotherModel() throws Exception {
        var response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(403);
        when(response.body())
                .thenReturn(
                        """
                        {"error":{"code":"AllocationQuota.FreeTierOnly"}}
                        """);
        when(http.send(any(), any())).thenReturn(response);

        var failure =
                assertThrows(
                        BusinessException.class,
                        () -> client("dummy").complete(List.of(), List.of()));
        assertTrue(failure.getMessage().contains("免费额度"));
        verify(http).send(any(), any());
        verifyNoMoreInteractions(http);
    }

    @Test
    void convertsProviderAuthFailureToBusinessError() throws Exception {
        var response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(401);
        when(response.body()).thenReturn("{}");
        when(http.send(any(), any())).thenReturn(response);
        assertThrows(BusinessException.class, () -> client("dummy").complete(List.of(), List.of()));
    }

    @Test
    void convertsTimeoutToBusinessError() throws Exception {
        when(http.send(any(), any())).thenThrow(new HttpTimeoutException("test timeout"));
        assertThrows(BusinessException.class, () -> client("dummy").complete(List.of(), List.of()));
    }

    @Test
    void recordsLatencyAndTokenUsagePerModel() throws Exception {
        var registry = new SimpleMeterRegistry();
        var response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body())
                .thenReturn(
                        """
                        {"choices":[{"message":{"role":"assistant","content":"好"}}],
                         "usage":{"prompt_tokens":120,"completion_tokens":30,"total_tokens":150}}
                        """);
        when(http.send(any(), any())).thenReturn(response);

        meteredClient(registry).complete(List.of(), List.of());

        var calls =
                registry.get("elm.agent.llm.calls")
                        .tag("model", "qwen4-max")
                        .tag("outcome", "success")
                        .timer();
        assertEquals(1, calls.count());
        var prompt = registry.get("elm.agent.llm.tokens").tag("type", "prompt").counter();
        var completion = registry.get("elm.agent.llm.tokens").tag("type", "completion").counter();
        assertEquals(120, prompt.count());
        assertEquals(30, completion.count());
    }

    @Test
    void recordsFailedCallsAsErrors() throws Exception {
        var registry = new SimpleMeterRegistry();
        when(http.send(any(), any())).thenThrow(new HttpTimeoutException("test timeout"));

        assertThrows(
                BusinessException.class,
                () -> meteredClient(registry).complete(List.of(), List.of()));

        var errors = registry.get("elm.agent.llm.calls").tag("outcome", "error").timer();
        assertEquals(1, errors.count());
    }

    DashScopeOpenAiClient meteredClient(SimpleMeterRegistry registry) {
        return new DashScopeOpenAiClient(
                http,
                URI.create("https://model.invalid/v1"),
                "dummy",
                Duration.ofSeconds(2),
                new AgentMetrics(registry));
    }
}
