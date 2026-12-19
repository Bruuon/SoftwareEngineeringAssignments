package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;

import elm.common.exception.BusinessException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 百炼文本重排序客户端（默认使用 {@code qwen3-rerank}）。
 */
public class DashScopeRerankClient implements RerankPort {
    private static final Logger LOG = LoggerFactory.getLogger(DashScopeRerankClient.class);
    public static final String DEFAULT_MODEL = "qwen3-rerank";
    public static final URI DEFAULT_ENDPOINT =
            URI.create("https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank");

    private final HttpClient http;
    private final URI endpoint;
    private final String key;
    private final String model;
    private final Duration timeout;
    private final AgentMetrics metrics;

    public DashScopeRerankClient(HttpClient http, URI endpoint, String key, Duration timeout) {
        this(http, endpoint, key, DEFAULT_MODEL, timeout, AgentMetrics.standalone());
    }

    public DashScopeRerankClient(
            HttpClient http,
            URI endpoint,
            String key,
            String model,
            Duration timeout,
            AgentMetrics metrics) {
        this.http = http;
        this.endpoint = endpoint == null ? DEFAULT_ENDPOINT : endpoint;
        this.key = key == null ? "" : key.trim();
        this.model = model == null || model.isBlank() ? DEFAULT_MODEL : model.trim();
        this.timeout = timeout;
        this.metrics = metrics == null ? AgentMetrics.standalone() : metrics;
    }

    @Override
    public boolean configured() {
        return !key.isEmpty();
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public List<RankedDocument> rerank(String query, List<String> documents, int topN) {
        if (!configured()) {
            throw new BusinessException(DashScopeOpenAiClient.MISSING_KEY);
        }
        if (documents == null || documents.isEmpty()) {
            return List.of();
        }
        int effectiveTopN = Math.max(1, Math.min(topN, documents.size()));
        var body = object().put("model", model);
        var input = body.putObject("input").put("query", query == null ? "" : query);
        var docs = input.putArray("documents");
        for (String document : documents) {
            docs.add(document == null || document.isBlank() ? " " : document);
        }
        body.putObject("parameters")
                .put("return_documents", false)
                .put("top_n", effectiveTopN);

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
                    throw new BusinessException("重排序模型的免费额度已用尽或到期，导购已暂停");
                }
                throw new BusinessException("百炼重排序服务调用失败，服务状态码 " + response.statusCode());
            }
            var root = parse(response.body());
            var usage = root.path("usage");
            if (usage.hasNonNull("total_tokens")) {
                long totalTokens = usage.path("total_tokens").asLong();
                LOG.debug("重排序模型用量 model={} docs={} tokens={}", model, documents.size(), totalTokens);
                metrics.recordTokens(model, totalTokens, 0);
            }
            var results = root.at("/output/results");
            if (!results.isArray()) {
                throw new BusinessException("百炼重排序服务返回格式异常");
            }
            List<RankedDocument> ranked = new ArrayList<>(results.size());
            for (JsonNode item : results) {
                int index = item.path("index").asInt(-1);
                if (index < 0 || index >= documents.size()) {
                    throw new BusinessException("百炼重排序服务返回了越界的序号 " + index);
                }
                double score = item.path("relevance_score").asDouble(0.0);
                ranked.add(new RankedDocument(index, score));
            }
            ranked.sort(Comparator.comparingDouble(RankedDocument::score).reversed());
            outcome = AgentMetrics.SUCCESS;
            return List.copyOf(ranked);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BusinessException("百炼重排序请求已中断");
        } catch (IOException unavailable) {
            throw new BusinessException("暂时无法连接百炼重排序服务，请稍后重试");
        } finally {
            metrics.recordRerankCall(model, outcome, Duration.ofNanos(System.nanoTime() - started));
        }
    }

    private static boolean freeQuotaExhausted(String body) {
        try {
            JsonNode error = JSON.readTree(body);
            if (error == null) {
                return false;
            }
            return "AllocationQuota.FreeTierOnly".equals(error.path("code").asText())
                    || "AllocationQuota.FreeTierOnly".equals(error.at("/error/code").asText());
        } catch (com.fasterxml.jackson.core.JsonProcessingException invalidJson) {
            return false;
        }
    }
}
