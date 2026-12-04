package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public class ConversationStore {
    private record Key(long user, String session) {}

    private final int maxSessions;
    private final int maxMessages;
    private final LinkedHashMap<Key, List<JsonNode>> histories =
            new LinkedHashMap<>(16, 0.75f, true);
    private final Object[] locks = new Object[64];

    public ConversationStore(int maxSessions, int maxMessages) {
        this.maxSessions = Math.max(1, maxSessions);
        this.maxMessages = Math.max(1, maxMessages);
        java.util.Arrays.setAll(locks, index -> new Object());
    }

    Object lock(long user, String session) {
        return locks[Math.floorMod(new Key(user, session).hashCode(), locks.length)];
    }

    public synchronized List<JsonNode> history(long user, String session) {
        return List.copyOf(histories.getOrDefault(new Key(user, session), List.of()));
    }

    public synchronized void append(long user, String session, JsonNode message) {
        List<JsonNode> history =
                histories.computeIfAbsent(new Key(user, session), key -> new ArrayList<>());
        history.add(message.deepCopy());
        if (history.size() > maxMessages) {
            history.remove(0);
        }
        if (histories.size() > maxSessions) {
            histories.remove(histories.keySet().iterator().next());
        }
    }

    public synchronized void appendTurn(
            long user, String session, JsonNode question, JsonNode answer) {
        append(user, session, question);
        append(user, session, answer);
    }

    public void clear(long user, String session) {
        synchronized (lock(user, session)) {
            synchronized (this) {
                histories.remove(new Key(user, session));
            }
        }
    }
}
