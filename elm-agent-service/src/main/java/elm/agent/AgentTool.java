package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

public interface AgentTool {
    String name();

    String description();

    Map<String, Object> parametersSchema();

    ToolExecutionResult execute(JsonNode arguments);

    default boolean retrieval() {
        return false;
    }
}
