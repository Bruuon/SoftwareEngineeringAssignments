package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

public record ToolExecutionResult(
        JsonNode data, List<JsonNode> cards, String trace, List<RetrievedContext> contexts) {

    public ToolExecutionResult(JsonNode data, List<JsonNode> cards, String trace) {
        this(data, cards, trace, List.of());
    }
}
