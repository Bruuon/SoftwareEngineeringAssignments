package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

public interface LlmChatPort {
    boolean configured();

    String model();

    JsonNode complete(List<JsonNode> messages, List<AgentTool> tools);
}
