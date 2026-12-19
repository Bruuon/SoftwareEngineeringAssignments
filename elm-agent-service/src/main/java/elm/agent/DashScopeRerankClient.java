package elm.agent;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

/** 百炼文本重排序客户端（默认使用 {@code qwen3-rerank}）。 */
public class DashScopeRerankClient implements RerankPort {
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
        this.endpoint = endpoint;
        this.key = key == null ? "" : key.trim();
        this.model = model;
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
    public List<RankedDocument> rerank(String query, List<String> documents, int topN) {
        return List.of();
    }
}
