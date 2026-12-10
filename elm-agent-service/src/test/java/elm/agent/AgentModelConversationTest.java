package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

class AgentModelConversationTest extends ToolFixtures {
    @Test
    void exchangesRealHttpMessagesAndReturnsTheToolCalculatedPrice() throws Exception {
        var json = new ObjectMapper();
        var requests = new CopyOnWriteArrayList<JsonNode>();
        var server =
                HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(
                "/v1/chat/completions",
                exchange -> {
                    try (exchange) {
                        requests.add(json.readTree(exchange.getRequestBody()));
                        String answer =
                                requests.size() == 1
                                        ?
                                                """
{"role":"assistant","tool_calls":[{"id":"deal-7","type":"function",
"function":{"name":"simulate_best_deal","arguments":%s}}]}
"""
                                                .formatted(
                                                        json.writeValueAsString(orderArguments()))
                                        :
                                        """
                                        {"role":"assistant","content":"两份牛肉饭，含配送费 39 元。"}
                                        """;
                        var body =
                                ("{\"choices\":[{\"message\":" + answer + "}]}")
                                        .getBytes(StandardCharsets.UTF_8);
                        exchange.sendResponseHeaders(200, body.length);
                        exchange.getResponseBody().write(body);
                    }
                });
        server.start();
        try {
            when(menu.snapshot(7L)).thenReturn(shops());
            when(coupons.snapshot(7L)).thenReturn(json("{\"owned\":[],\"claimable\":[]}"));
            List<AgentTool> tools =
                    List.of(
                            new SearchMenuTool(menu),
                            new AvailableCouponsTool(coupons),
                            new InspectCartTool(cart),
                            new QuickActionsTool(),
                            new BestDealSimulatorTool(menu, coupons));
            var port =
                    new DashScopeOpenAiClient(
                            HttpClient.newHttpClient(),
                            URI.create("http://localhost:" + server.getAddress().getPort() + "/v1"),
                            "local-test",
                            Duration.ofSeconds(5));
            var store = mock(ConversationStore.class);
            when(store.lock(8, "lunch")).thenReturn(new Object());
            var service = new AgentServiceImpl(port, tools, store, 5);
            var response = service.reply(8, "lunch", "两份牛肉饭多少钱", 7L);
            assertEquals(5, requests.get(0).required("tools").size());
            assertEquals(2, requests.size());
            var messages = requests.get(1).required("messages");
            var toolReply = messages.get(messages.size() - 1);
            assertEquals("deal-7", toolReply.required("tool_call_id").asText());
            assertEquals(
                    39,
                    json.readTree(toolReply.required("content").asText())
                            .required("payableAmount")
                            .asInt());
            assertEquals(39, response.at("/cards/0/payableAmount").asInt());
            assertTrue(response.required("reply").asText().contains("39"));
        } finally {
            server.stop(0);
        }
    }

    private static String orderArguments() {
        return
        """
        {"shopId":7,"items":[{"itemType":1,"itemId":11,"quantity":2}]}
        """;
    }
}
