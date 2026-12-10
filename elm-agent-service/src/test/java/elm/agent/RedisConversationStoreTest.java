package elm.agent;

import static elm.agent.AgentJson.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

@EnabledIfEnvironmentVariable(named = "AGENT_TEST_REDIS_PORT", matches = "[0-9]+")
class RedisConversationStoreTest {
    private LettuceConnectionFactory connection;

    @BeforeEach
    void connect() {
        int port = Integer.parseInt(System.getenv("AGENT_TEST_REDIS_PORT"));
        connection =
                new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", port));
        connection.afterPropertiesSet();
    }

    @AfterEach
    void disconnect() {
        connection.destroy();
    }

    @Test
    void restoresHistoryAndUsesItForTheNextTurnWithANewConnection() {
        var first = store(3, 16);
        var question = message("user", "不要辣");
        var answer = object().put("role", "assistant").put("content", "推荐牛肉饭");
        answer.putArray("cards").addObject().put("shopId", 42);
        answer.putArray("toolTraces").add("已查询菜单");
        first.appendTurn(1, "lunch", question, answer);

        disconnect();
        connect();
        var restarted = store(3, 16);
        try {
            assertEquals(List.of(question, answer), restarted.history(1, "lunch"));

            var model = mock(LlmChatPort.class);
            when(model.configured()).thenReturn(true);
            when(model.complete(anyList(), anyList())).thenReturn(message("assistant", "还有清汤面"));
            var service = new AgentServiceImpl(model, List.of(), restarted, 5);
            assertEquals("还有清汤面", service.reply(1, "lunch", "还有别的吗", null).path("reply").asText());

            var request = ArgumentCaptor.forClass(List.class);
            verify(model).complete(request.capture(), anyList());
            assertEquals(question, request.getValue().get(1));
            assertEquals(message("assistant", "推荐牛肉饭"), request.getValue().get(2));
            assertEquals(4, restarted.history(1, "lunch").size());
        } finally {
            restarted.clear(1, "lunch");
        }
    }

    @Test
    void trimsHistoryAndEvictsTheLeastRecentlyUsedSessionAcrossCustomers() {
        var store = store(2, 2);
        try {
            store.appendTurn(1, "same", message("user", "旧问题"), message("assistant", "旧回答"));
            var question = message("user", "新问题");
            var answer = message("assistant", "新回答");
            store.appendTurn(1, "same", question, answer);
            store.appendTurn(2, "same", message("user", "另一位顾客"), message("assistant", "你好"));

            assertEquals(List.of(question, answer), store.history(1, "same"));
            store.appendTurn(1, "other", question, answer);
            assertTrue(store.history(2, "same").isEmpty());

            store.clear(1, "same");
            assertTrue(store.history(1, "same").isEmpty());
            assertEquals(List.of(question, answer), store.history(1, "other"));
        } finally {
            store.clear(1, "same");
            store.clear(2, "same");
            store.clear(1, "other");
        }
    }

    private ConversationStore store(int maxSessions, int maxMessages) {
        return new ConversationStore(new StringRedisTemplate(connection), maxSessions, maxMessages);
    }
}
