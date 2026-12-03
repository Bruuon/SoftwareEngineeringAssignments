package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public class AgentServiceImpl {
    public AgentServiceImpl(LlmChatPort model, List<AgentTool> tools, ConversationStore store,
            int maxSteps) {
    }

    public JsonNode status() {
        throw new UnsupportedOperationException("TODO");
    }

    public JsonNode reply(long user, String session, String message, Long currentShopId) {
        throw new UnsupportedOperationException("TODO");
    }
}
