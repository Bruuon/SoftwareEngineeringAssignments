package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

public class ConversationStore {
    private static final String SESSION_PREFIX = "elm:agent:session:";
    private static final String RECENT_SESSIONS = "elm:agent:recent-sessions";

    private static final RedisScript<List> READ_HISTORY = new DefaultRedisScript<>(
            """
            local messages = redis.call('LRANGE', KEYS[1], 0, -1)
            if #messages > 0 then
                redis.call('LREM', KEYS[2], 0, KEYS[1])
                redis.call('LPUSH', KEYS[2], KEYS[1])
            end
            return messages
            """,
            List.class);

    private static final RedisScript<Void> APPEND_TURN = new DefaultRedisScript<>(
            """
            redis.call('RPUSH', KEYS[1], ARGV[1], ARGV[2])
            redis.call('LTRIM', KEYS[1], -tonumber(ARGV[3]), -1)
            redis.call('LREM', KEYS[2], 0, KEYS[1])
            redis.call('LPUSH', KEYS[2], KEYS[1])
            while redis.call('LLEN', KEYS[2]) > tonumber(ARGV[4]) do
                redis.call('DEL', redis.call('RPOP', KEYS[2]))
            end
            """);

    private static final RedisScript<Void> CLEAR = new DefaultRedisScript<>(
            """
            redis.call('DEL', KEYS[1])
            redis.call('LREM', KEYS[2], 0, KEYS[1])
            """);

    private final StringRedisTemplate redis;
    private final String maxSessions;
    private final String maxMessages;
    private final Object[] locks = new Object[64];

    public ConversationStore(StringRedisTemplate redis, int maxSessions, int maxMessages) {
        this.redis = redis;
        this.maxSessions = Integer.toString(Math.max(1, maxSessions));
        this.maxMessages = Integer.toString(Math.max(1, maxMessages));
        java.util.Arrays.setAll(locks, index -> new Object());
    }

    Object lock(long user, String session) {
        return locks[Math.floorMod(key(user, session).hashCode(), locks.length)];
    }

    public List<JsonNode> history(long user, String session) {
        List<?> messages = redis.execute(READ_HISTORY, keys(user, session));
        return messages.stream().map(message -> AgentJson.parse((String) message)).toList();
    }

    public void appendTurn(long user, String session, JsonNode question, JsonNode answer) {
        redis.execute(
                APPEND_TURN, keys(user, session), question.toString(), answer.toString(),
                maxMessages, maxSessions);
    }

    public void clear(long user, String session) {
        synchronized (lock(user, session)) {
            redis.execute(CLEAR, keys(user, session));
        }
    }

    private static List<String> keys(long user, String session) {
        return List.of(key(user, session), RECENT_SESSIONS);
    }

    private static String key(long user, String session) {
        return SESSION_PREFIX + user + ":" + session;
    }
}
