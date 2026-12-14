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
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * 百炼 OpenAI 兼容文本向量客户端（默认使用 {@code text-embedding-v4}，1024 维，自动按单批最多 10 条拆分请求）。
 */
public class DashScopeEmbeddingClient implements EmbeddingPort {
    private static final Logger LOG = LoggerFactory.getLogger(DashScopeEmbeddingClient.class);
    public static final int MAX_BATCH_SIZE = 10;
    public static final String DEFAULT_MODEL = "text-embedding-v4";
    public static final int DEFAULT_DIMENSIONS = 1024;

    private final HttpClient http;
    private final URI endpoint;
    private final String key;
    private final String model;
    private final int dimensions;
    private final Duration timeout;
    private final AgentMetrics metrics;

    public DashScopeEmbeddingClient(HttpClient http, URI base, String key, Duration timeout) {
        this(
                http,
                base,
                key,
                DEFAULT_MODEL,
                DEFAULT_DIMENSIONS,
                timeout,
                AgentMetrics.standalone());
    }

    public DashScopeEmbeddingClient(
            HttpClient http,
            URI base,
            String key,
            String model,
            int dimensions,
            Duration timeout,
            AgentMetrics metrics) {
        this.http = http;
        this.endpoint = URI.create(base.toString().replaceAll("/+$", "") + "/embeddings");
        this.key = key == null ? "" : key.trim();
        this.model = model;
        this.dimensions = dimensions;
        this.timeout = timeout;
        this.metrics = metrics;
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
    public int dimensions() {
        return dimensions;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (!configured()) {
            throw new BusinessException(DashScopeOpenAiClient.MISSING_KEY);
        }
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        List<float[]> allVectors = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += MAX_BATCH_SIZE) {
            int end = Math.min(start + MAX_BATCH_SIZE, texts.size());
            allVectors.addAll(embedSingleBatch(texts.subList(start, end)));
        }
        return List.copyOf(allVectors);
    }

    private List<float[]> embedSingleBatch(List<String> batch) {
        var body =
                object().put("model", model)
                        .put("dimensions", dimensions)
                        .put("encoding_format", "base64");
        var input = body.putArray("input");
        for (String text : batch) {
            input.add(text == null || text.isBlank() ? " " : text);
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
                    throw new BusinessException("向量模型的免费额度已用尽或到期，导购已暂停");
                }
                throw new BusinessException("百炼向量服务调用失败，服务状态码 " + response.statusCode());
            }
            var root = parse(response.body());
            var usage = root.path("usage");
            if (usage.hasNonNull("prompt_tokens")) {
                long promptTokens = usage.path("prompt_tokens").asLong();
                LOG.debug("向量模型用量 model={} batch={} tokens={}", model, batch.size(), promptTokens);
                metrics.recordTokens(model, promptTokens, 0);
            }
            var data = root.path("data");
            if (!data.isArray() || data.size() != batch.size()) {
                throw new BusinessException("百炼向量服务返回条数与输入不一致");
            }
            float[][] ordered = new float[batch.size()][];
            for (int i = 0; i < data.size(); i++) {
                JsonNode item = data.get(i);
                int index = item.hasNonNull("index") ? item.get("index").asInt() : i;
                if (index < 0 || index >= batch.size()) {
                    throw new BusinessException("百炼向量服务返回了越界的序号 " + index);
                }
                ordered[index] = normalize(decodeVector(item.get("embedding")));
            }
            for (float[] vector : ordered) {
                if (vector == null) {
                    throw new BusinessException("百炼向量服务缺少部分条目的向量结果");
                }
            }
            outcome = AgentMetrics.SUCCESS;
            return Arrays.asList(ordered);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BusinessException("百炼向量请求已中断");
        } catch (IOException unavailable) {
            throw new BusinessException("暂时无法连接百炼向量服务，请稍后重试");
        } finally {
            metrics.recordEmbeddingCall(
                    model, outcome, Duration.ofNanos(System.nanoTime() - started));
        }
    }

    private static float[] decodeVector(JsonNode node) {
        if (node == null || node.isNull()) {
            throw new BusinessException("百炼向量结果为空");
        }
        if (node.isTextual()) {
            byte[] bytes = Base64.getDecoder().decode(node.asText());
            if (bytes.length == 0 || bytes.length % Float.BYTES != 0) {
                throw new BusinessException("百炼 Base64 向量字节长度非法");
            }
            ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            float[] vector = new float[bytes.length / Float.BYTES];
            for (int i = 0; i < vector.length; i++) {
                vector[i] = buffer.getFloat();
            }
            return vector;
        }
        if (node.isArray() && !node.isEmpty()) {
            float[] vector = new float[node.size()];
            for (int i = 0; i < node.size(); i++) {
                vector[i] = (float) node.get(i).asDouble();
            }
            return vector;
        }
        throw new BusinessException("不支持的向量编码格式");
    }

    private static float[] normalize(float[] vector) {
        double normSquared = 0.0;
        for (float v : vector) {
            normSquared += (double) v * v;
        }
        if (normSquared == 0.0) {
            return vector;
        }
        float invNorm = (float) (1.0 / Math.sqrt(normSquared));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= invNorm;
        }
        return vector;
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
