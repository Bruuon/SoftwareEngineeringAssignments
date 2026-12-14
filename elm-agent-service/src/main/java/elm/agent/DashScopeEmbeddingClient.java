package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;

import elm.common.exception.BusinessException;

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

/** 初代基础文本向量客户端（默认使用 {@code text-embedding-v3}，512 维）。 */
public class DashScopeEmbeddingClient implements EmbeddingPort {
    public static final int MAX_BATCH_SIZE = 10;
    public static final String DEFAULT_MODEL = "text-embedding-v3";
    public static final int DEFAULT_DIMENSIONS = 512;

    private final HttpClient http;
    private final URI endpoint;
    private final String key;
    private final String model;
    private final int dimensions;
    private final Duration timeout;

    public DashScopeEmbeddingClient(HttpClient http, URI base, String key, Duration timeout) {
        this(http, base, key, DEFAULT_MODEL, DEFAULT_DIMENSIONS, timeout);
    }

    public DashScopeEmbeddingClient(
            HttpClient http,
            URI base,
            String key,
            String model,
            int dimensions,
            Duration timeout) {
        this.http = http;
        this.endpoint = URI.create(base.toString().replaceAll("/+$", "") + "/embeddings");
        this.key = key == null ? "" : key.trim();
        this.model = model;
        this.dimensions = dimensions;
        this.timeout = timeout;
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
        List<float[]> all = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += MAX_BATCH_SIZE) {
            int end = Math.min(start + MAX_BATCH_SIZE, texts.size());
            all.addAll(embedBatch(texts.subList(start, end)));
        }
        return List.copyOf(all);
    }

    private List<float[]> embedBatch(List<String> batch) {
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
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new BusinessException("百炼向量服务调用失败，状态码 " + response.statusCode());
            }
            var data = parse(response.body()).path("data");
            float[][] ordered = new float[batch.size()][];
            for (int i = 0; i < data.size(); i++) {
                JsonNode item = data.get(i);
                int index = item.hasNonNull("index") ? item.get("index").asInt() : i;
                ordered[index] = decodeVector(item.get("embedding"));
            }
            return Arrays.asList(ordered);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BusinessException("百炼向量请求已中断");
        } catch (IOException unavailable) {
            throw new BusinessException("暂时无法连接百炼向量服务");
        }
    }

    private static float[] decodeVector(JsonNode node) {
        if (node.isTextual()) {
            byte[] bytes = Base64.getDecoder().decode(node.asText());
            ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            float[] vector = new float[bytes.length / Float.BYTES];
            for (int i = 0; i < vector.length; i++) {
                vector[i] = buffer.getFloat();
            }
            return vector;
        }
        float[] vector = new float[node.size()];
        for (int i = 0; i < node.size(); i++) {
            vector[i] = (float) node.get(i).asDouble();
        }
        return vector;
    }
}
