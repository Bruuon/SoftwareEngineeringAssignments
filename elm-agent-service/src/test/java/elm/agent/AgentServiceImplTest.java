package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

class AgentServiceImplTest extends ToolFixtures {
    final LlmChatPort model = mock(LlmChatPort.class);
    final AgentTool tool = mock(AgentTool.class);
    final ConversationStore store = mock(ConversationStore.class);

    AgentServiceImpl service() {
        when(tool.name()).thenReturn("inspect_current_cart");
        when(store.lock(anyLong(), anyString())).thenReturn(new Object());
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
    void returnsSeparateEvidenceForWalletAndCancellationRules() throws Exception {
        var rules = new PlatformRulesTool();
        var service = new AgentServiceImpl(model, List.of(rules), store, 5);
        when(store.lock(1, "lunch")).thenReturn(new Object());
        when(model.configured()).thenReturn(true);
        var request = AgentJson.object().put("role", "assistant");
        var calls = request.putArray("tool_calls");
        for (String topic : List.of("wallet_payment", "order_cancel")) {
            calls.addObject().put("id", topic).put("type", "function").putObject("function")
                    .put("name", rules.name())
                    .put("arguments", AgentJson.object().put("topic", topic).toString());
        }
        when(model.complete(anyList(), eq(List.of(rules))))
                .thenReturn(request, AgentJson.message("assistant", "先扣赠金，待派送时可取消。"));

        var reply = service.reply(1, "lunch", "钱包先扣什么？下单后还能取消吗？", null, true);

        assertEquals(2, reply.path("contexts").size());
        assertEquals("rule:wallet_payment", reply.at("/contexts/0/id").asText());
        assertEquals("rule:order_cancel", reply.at("/contexts/1/id").asText());
    }

    @Test
    void routesPlatformRulesToTheLookupTool() throws Exception {
        var rules = new PlatformRulesTool();
        var service = new AgentServiceImpl(model, List.of(rules), store, 5);
        when(store.lock(1, "lunch")).thenReturn(new Object());
        when(model.configured()).thenReturn(true);
        var request = call("rule-1");
        var function = (ObjectNode) request.at("/tool_calls/0/function");
        function.put("name", rules.name());
        function.put("arguments", AgentJson.object().put("topic", "free_delivery").toString());
        when(model.complete(anyList(), eq(List.of(rules))))
                .thenReturn(request, AgentJson.message("assistant", "按商品小计判断。"));

        var reply = service.reply(1, "lunch", "免配送费券的门槛怎么算？", null, true);

        var captured = ArgumentCaptor.forClass(List.class);
        verify(model, times(2)).complete(captured.capture(), anyList());
        List<JsonNode> messages = captured.getValue();
        String prompt = messages.get(0).path("content").asText();
        assertTrue(prompt.contains(rules.name()));
        assertTrue(prompt.contains("积分抵扣"));
        assertTrue(prompt.contains("钱包"));
        assertTrue(prompt.contains("分别查询"));
        assertTrue(prompt.contains("无法查询个人钱包余额"));
        var result = messages.get(messages.size() - 1);
        assertEquals("rule-1", result.path("tool_call_id").asText());
        var answer = json(result.path("content").asText()).required("answer").asText();
        assertTrue(answer.contains("商品小计"));
        assertEquals("rule:free_delivery", reply.at("/contexts/0/id").asText());
        assertEquals(answer, reply.at("/contexts/0/text").asText());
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
        ObjectNode answer = reply.deepCopy();
        answer.put("role", "assistant").put("content", "试试牛肉饭");
        verify(store).appendTurn(1, "lunch", AgentJson.message("user", "推荐"), answer);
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
}
