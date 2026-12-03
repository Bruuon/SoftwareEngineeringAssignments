package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import elm.api.client.AgentMenuClient;

import java.util.Map;

public class SearchMenuTool implements AgentTool {
    public SearchMenuTool(AgentMenuClient menu) {
    }

    public String name() {
        throw new UnsupportedOperationException("TODO");
    }

    public String description() {
        throw new UnsupportedOperationException("TODO");
    }

    public Map<String, Object> parametersSchema() {
        throw new UnsupportedOperationException("TODO");
    }

    public ToolExecutionResult execute(JsonNode arguments) {
        throw new UnsupportedOperationException("TODO");
    }
}
