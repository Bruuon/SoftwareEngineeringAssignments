package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;

import elm.common.exception.BusinessException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;

public class DashScopeOpenAiClient implements LlmChatPort {
    private static final Logger LOG = LoggerFactory.getLogger(DashScopeOpenAiClient.class);
    static final String MISSING_KEY = "AI 助手尚未配置 API Key，请先在服务端配置 DASHSCOPE_API_KEY";
    private final HttpClient http;
    private final URI endpoint;
    private final String key;
    private static final String MODEL = "qwen4-max";
    private final Duration timeout;
    private final AgentMetrics metrics;

    public DashScopeOpenAiClient(HttpClient http, URI base, String key, Duration timeout) {
        this(http, base, key, timeout, AgentMetrics.standalone());
    }

    public DashScopeOpenAiClient(
            HttpClient http, URI base, String key, Duration timeout, AgentMetrics metrics) {
        this.http = http;
        endpoint = URI.create(base.toString().replaceAll("/+$", "") + "/chat/completions");
        this.key = key.trim();
        this.timeout = timeout;
        this.metrics = metrics;
    }

    public boolean configured() {
        return !key.isEmpty();
    }

    public String model() {
        return MODEL;
    }

    public JsonNode complete(List<JsonNode> messages, List<AgentTool> tools) {
        if (!configured()) {
            throw new BusinessException(MISSING_KEY);
        }
        var body = object().put("model", MODEL).put("enable_thinking", false);
        body.set("messages", JSON.valueToTree(messages));
        var definitions = body.putArray("tools");
        for (AgentTool tool : tools) {
            var function = definitions.addObject().put("type", "function").putObject("function");
            function.put("name", tool.name()).put("description", tool.description());
            function.set("parameters", JSON.valueToTree(tool.parametersSchema()));
        }
        var request =
                HttpRequest.newBuilder(endpoint)
                        .timeout(timeout)
                        .header("Authorization", "Bearer " + key)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                        .build();
        long started = System.nanoTime();
        String outcome = AgentMetrics.ERROR;
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                if (response.statusCode() == 403 && freeQuotaExhausted(response.body())) {
                    throw new BusinessException("导购模型的免费额度已用尽或到期，导购已暂停");
                }
                throw new BusinessException("百炼调用失败，服务状态码 " + response.statusCode());
            }
            var completion = parse(response.body());
            var usage = completion.path("usage");
            if (usage.hasNonNull("total_tokens")) {
                LOG.info(
                        "模型用量 model={} input={} output={} total={}",
                        MODEL,
                        usage.path("prompt_tokens").asLong(),
                        usage.path("completion_tokens").asLong(),
                        usage.path("total_tokens").asLong());
                metrics.recordTokens(
                        MODEL,
                        usage.path("prompt_tokens").asLong(),
                        usage.path("completion_tokens").asLong());
            }
            var message = completion.at("/choices/0/message");
            if (!message.isObject()) {
                throw new BusinessException("百炼未返回有效回复");
            }
            outcome = AgentMetrics.SUCCESS;
            return message;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BusinessException("百炼请求已中断");
        } catch (IOException unavailable) {
            throw new BusinessException("暂时无法连接百炼，请稍后重试");
        } finally {
            metrics.recordLlmCall(
                    MODEL, outcome, Duration.ofNanos(System.nanoTime() - started));
        }
    }

    private static boolean freeQuotaExhausted(String body) {
        try {
            JsonNode error = JSON.readTree(body);
            return error != null
                    && "AllocationQuota.FreeTierOnly".equals(error.at("/error/code").asText());
        } catch (com.fasterxml.jackson.core.JsonProcessingException invalidJson) {
            return false;
        }
    }
}
