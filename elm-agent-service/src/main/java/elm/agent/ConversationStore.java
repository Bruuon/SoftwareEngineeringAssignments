package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public class ConversationStore {
    public ConversationStore(int maxSessions, int maxMessages) {
    }

    public List<JsonNode> history(long user, String session) {
        throw new UnsupportedOperationException("TODO");
    }

    public void append(long user, String session, JsonNode message) {
        throw new UnsupportedOperationException("TODO");
    }

    public void clear(long user, String session) {
        throw new UnsupportedOperationException("TODO");
    }
}
