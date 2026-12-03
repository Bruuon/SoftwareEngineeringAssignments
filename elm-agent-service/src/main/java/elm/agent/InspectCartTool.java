package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import elm.api.client.AgentCartClient;

import java.util.Map;

public class InspectCartTool implements AgentTool {
    public InspectCartTool(AgentCartClient cart) {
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
