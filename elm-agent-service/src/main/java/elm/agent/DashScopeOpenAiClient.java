package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

public class DashScopeOpenAiClient implements LlmChatPort {
    public DashScopeOpenAiClient(HttpClient http, URI base, String key, String model, Duration timeout) {
    }

    public boolean configured() {
        throw new UnsupportedOperationException("TODO");
    }

    public String model() {
        throw new UnsupportedOperationException("TODO");
    }

    public JsonNode complete(List<JsonNode> messages, List<AgentTool> tools) {
        throw new UnsupportedOperationException("TODO");
    }
}
