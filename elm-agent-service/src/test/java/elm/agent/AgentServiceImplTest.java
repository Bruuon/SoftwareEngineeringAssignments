package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

class AgentServiceImplTest extends ToolFixtures {
    final LlmChatPort model = mock(LlmChatPort.class);
    final AgentTool tool = mock(AgentTool.class);
    final ConversationStore store = new ConversationStore(20, 16);

    AgentServiceImpl service() {
        when(tool.name()).thenReturn("inspect_current_cart");
        return new AgentServiceImpl(model, List.of(tool), store, 5);
    }

    JsonNode call(String id) throws Exception {
        return json(
                        """
                        {"role":"assistant","tool_calls":[{"id":"%s","type":"function",
                         "function":{"name":"inspect_current_cart","arguments":"{}"}}]}
                        """
                        .formatted(id));
    }

    @Test
    void statusExposesModelAndFourDistinctPromptsWithoutInference() {
        when(model.model()).thenReturn("qwen-plus");
        var status = service().status();
        assertFalse(status.required("configured").asBoolean());
        assertEquals("qwen-plus", status.required("model").asText());
        var prompts = status.required("suggestedPrompts");
        assertEquals(4, prompts.size());
        var distinct = new java.util.HashSet<String>();
        prompts.forEach(prompt -> distinct.add(prompt.asText()));
        assertEquals(4, distinct.size());
        verify(model, never()).complete(anyList(), anyList());
    }

    @Test
    void missingKeyHasActionableMessage() {
        var error =
                assertThrows(
                        BusinessException.class, () -> service().reply(1, "lunch", "推荐", null));
        assertEquals("AI 助手尚未配置 API Key，请先在服务端配置 DASHSCOPE_API_KEY", error.getMessage());
        verify(model, never()).complete(anyList(), anyList());
    }

    @Test
    void directReplyIsSavedForFollowUp() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.complete(anyList(), anyList()))
                .thenReturn(json("{\"role\":\"assistant\",\"content\":\"试试牛肉饭\"}"));
        var reply = service().reply(1, "lunch", "推荐", null);
        assertEquals("试试牛肉饭", reply.required("reply").asText());
        assertEquals("lunch", reply.required("sessionId").asText());
        assertEquals(0, reply.required("cards").size());
        assertTrue(store.history(1, "lunch").toString().contains("试试牛肉饭"));
    }

    @Test
    void feedsToolResultsBackWithCallIdAndCollectsCardsAndTrace() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.complete(anyList(), anyList()))
                .thenReturn(
                        call("first"),
                        call("second"),
                        json("{\"role\":\"assistant\",\"content\":\"推荐轻食\"}"));
        var card = json("{\"type\":\"SHOP_JUMP_CARD\",\"shopId\":42}");
        when(tool.execute(any()))
                .thenReturn(
                        new ToolExecutionResult(
                                json("{\"shortAmount\":2}"), List.of(card), "已查询购物车"));
        var reply = service().reply(1, "dinner", "这家店呢", 42L);
        assertEquals("推荐轻食", reply.required("reply").asText());
        assertEquals(card, reply.at("/cards/0"));
        assertEquals("已查询购物车", reply.at("/toolTraces/0").asText());
        verify(tool, times(2)).execute(json("{}"));
        var captured = ArgumentCaptor.forClass(List.class);
        verify(model, times(3)).complete(captured.capture(), anyList());
        assertTrue(captured.getAllValues().get(0).toString().contains("42"));
        for (String id : List.of("first", "second")) {
            List<JsonNode> last = captured.getAllValues().get(2);
            assertTrue(
                    last.stream()
                            .anyMatch(
                                    item ->
                                            id.equals(item.path("tool_call_id").asText())
                                                    && item.path("content")
                                                            .asText()
                                                            .contains("shortAmount")));
        }
    }

    @Test
    void stopsAfterConfiguredNumberOfToolRounds() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.complete(anyList(), anyList())).thenReturn(call("again"));
        when(tool.execute(any())).thenReturn(new ToolExecutionResult(json("{}"), List.of(), "查询"));
        var service = service();
        try {
            service.reply(1, "loop", "推荐", null);
        } catch (BusinessException expected) {
            assertFalse(expected.getMessage().isBlank());
        }
        verify(tool, times(5)).execute(any());
        verify(model, atMost(6)).complete(anyList(), anyList());
    }

    @Test
    void sameSessionIdIsIsolatedByCustomerAndClearingAffectsOnlyOwner() throws Exception {
        store.append(1, "same", json("{\"content\":\"first\"}"));
        assertTrue(store.history(2, "same").isEmpty());
        store.append(2, "same", json("{\"content\":\"second\"}"));
        store.clear(1, "same");
        assertTrue(store.history(1, "same").isEmpty());
        assertEquals("second", store.history(2, "same").get(0).get("content").asText());
    }

    @Test
    void historyAndSessionCountAreBounded() throws Exception {
        var limited = new ConversationStore(1, 2);
        for (int number = 0; number < 3; number++) {
            limited.append(1, "first", json("{\"content\":" + number + "}"));
        }
        assertEquals(2, limited.history(1, "first").size());
        assertEquals(1, limited.history(1, "first").get(0).path("content").asInt());
        limited.append(1, "next", json("{}"));
        assertTrue(limited.history(1, "first").isEmpty());
    }
}
