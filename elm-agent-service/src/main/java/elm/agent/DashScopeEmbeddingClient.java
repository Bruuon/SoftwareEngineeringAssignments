package elm.agent;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

/**
 * 百炼 OpenAI 兼容文本向量客户端（默认使用 {@code text-embedding-v4}，1024 维，自动按单批最多 10 条拆分请求）。
 */
public class DashScopeEmbeddingClient implements EmbeddingPort {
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
        throw new UnsupportedOperationException("TODO");
    }
}
