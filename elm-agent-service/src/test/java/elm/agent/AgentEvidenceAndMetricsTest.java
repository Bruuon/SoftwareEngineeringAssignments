package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;

import elm.common.exception.BusinessException;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;

import java.util.List;

class AgentEvidenceAndMetricsTest extends ToolFixtures {
    final LlmChatPort model = mock(LlmChatPort.class);
    final AgentTool search = mock(AgentTool.class);
    final AgentTool cartTool = mock(AgentTool.class);
    final ConversationStore store = mock(ConversationStore.class);
    final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    AgentServiceImpl service() {
        when(search.name()).thenReturn("search_shops_and_menu");
        when(search.retrieval()).thenReturn(true);
        when(cartTool.name()).thenReturn("inspect_current_cart");
        when(model.configured()).thenReturn(true);
        when(store.lock(anyLong(), anyString())).thenReturn(new Object());
        return new AgentServiceImpl(
                model, List.of(search, cartTool), store, 5, new AgentMetrics(registry));
    }

    JsonNode call(String id, String tool) throws Exception {
        return json(
                """
                {"role":"assistant","tool_calls":[{"id":"%s","type":"function",
                 "function":{"name":"%s","arguments":"{}"}}]}
                """
                        .formatted(id, tool));
    }

    JsonNode answer(String content) throws Exception {
        return json("{\"role\":\"assistant\",\"content\":\"" + content + "\"}");
    }

    ToolExecutionResult menuHit() throws Exception {
        return new ToolExecutionResult(
                json("[{\"shopId\":7}]"),
                List.of(),
                "已检索 1 家营业店铺",
                List.of(new RetrievedContext("dish:11", "店铺：轻食；菜品：牛肉饭，价格 18 元")));
    }

    @Test
    void includeContextsReturnsRetrievedEvidenceButKeepsItOutOfHistory() throws Exception {
        var service = service();
        when(model.complete(anyList(), anyList()))
                .thenReturn(call("first", "search_shops_and_menu"), answer("试试牛肉饭"));
        when(search.execute(any())).thenReturn(menuHit());

        var reply = service.reply(1, "eval", "推荐牛肉", null, true);

        assertEquals("search_shops_and_menu", reply.at("/contexts/0/tool").asText());
        assertEquals("dish:11", reply.at("/contexts/0/id").asText());
        assertTrue(reply.at("/contexts/0/text").asText().contains("牛肉饭"));
        assertFalse(store.history(1, "eval").toString().contains("contexts"));
    }

    @Test
    void contextsAreOmittedUnlessRequested() throws Exception {
        var service = service();
        when(model.complete(anyList(), anyList()))
                .thenReturn(call("first", "search_shops_and_menu"), answer("试试牛肉饭"));
        when(search.execute(any())).thenReturn(menuHit());

        var reply = service.reply(1, "plain", "推荐牛肉", null);

        assertFalse(reply.has("contexts"));
    }

    @Test
    void nonRetrievalToolContributesItsWholeResultAsOneContext() throws Exception {
        var service = service();
        when(model.complete(anyList(), anyList()))
                .thenReturn(call("first", "inspect_current_cart"), answer("还差 2 元"));
        when(cartTool.execute(any()))
                .thenReturn(
                        new ToolExecutionResult(
                                json("{\"shortAmount\":2}"), List.of(), "已查询购物车"));

        var reply = service.reply(1, "eval", "还差多少", 7L, true);

        assertEquals("tool:inspect_current_cart", reply.at("/contexts/0/id").asText());
        assertTrue(reply.at("/contexts/0/text").asText().contains("shortAmount"));
    }

    @Test
    void recordsReplyLatencyToolCallsStepsAndEmptyRetrievals() throws Exception {
        var service = service();
        when(model.complete(anyList(), anyList()))
                .thenReturn(
                        call("first", "search_shops_and_menu"),
                        call("second", "search_shops_and_menu"),
                        answer("没有找到"));
        when(search.execute(any()))
                .thenReturn(
                        menuHit(),
                        new ToolExecutionResult(json("[]"), List.of(), "已检索 0 家营业店铺"));

        service.reply(1, "metrics", "推荐寿司", null);

        var toolCalls =
                registry.get("elm.agent.tool.calls")
                        .tag("tool", "search_shops_and_menu")
                        .tag("outcome", "success")
                        .timer();
        assertEquals(2, toolCalls.count());
        var empty =
                registry.get("elm.agent.tool.empty.retrievals")
                        .tag("tool", "search_shops_and_menu")
                        .counter();
        assertEquals(1, empty.count());
        var retrieved =
                registry.get("elm.agent.tool.retrieved.contexts")
                        .tag("tool", "search_shops_and_menu")
                        .summary();
        assertEquals(2, retrieved.count());
        assertEquals(1, retrieved.totalAmount());
        assertEquals(1, registry.get("elm.agent.replies").tag("outcome", "answered").timer().count());
        assertEquals(2, registry.get("elm.agent.reply.tool.steps").summary().totalAmount());
    }

    @Test
    void failedToolAndFailedReplyAreCountedAsErrors() throws Exception {
        var service = service();
        when(model.complete(anyList(), anyList()))
                .thenReturn(call("first", "inspect_current_cart"));
        when(cartTool.execute(any())).thenThrow(new BusinessException("购物车服务不可用"));

        assertThrows(BusinessException.class, () -> service.reply(1, "broken", "看看购物车", 7L));

        var toolErrors =
                registry.get("elm.agent.tool.calls")
                        .tag("tool", "inspect_current_cart")
                        .tag("outcome", "error")
                        .timer();
        assertEquals(1, toolErrors.count());
        assertEquals(1, registry.get("elm.agent.replies").tag("outcome", "failed").timer().count());
    }

    @Test
    void keepsOnlyDistinctEvidenceWithoutHidingRepeatedCallsOrUpdatedPrices() throws Exception {
        var service = service();
        var updated = new ToolExecutionResult(
                json("[]"), List.of(), "价格更新", List.of(new RetrievedContext("dish:11", "现价 20 元")));
        when(model.complete(anyList(), anyList()))
                .thenReturn(
                        call("one", "search_shops_and_menu"),
                        call("two", "search_shops_and_menu"),
                        call("three", "search_shops_and_menu"),
                        answer("现价 20 元"));
        when(search.execute(any())).thenReturn(menuHit(), menuHit(), updated);

        var reply = service.reply(1, "eval", "牛肉饭多少钱？", null, true);

        assertEquals(3, reply.path("toolTraces").size());
        assertEquals(2, reply.path("contexts").size());
        assertTrue(reply.at("/contexts/0/text").asText().contains("18 元"));
        assertEquals("现价 20 元", reply.at("/contexts/1/text").asText());
    }
}
