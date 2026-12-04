package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;

import elm.api.client.*;

import org.springframework.stereotype.Component;

import java.math.*;
import java.util.*;

@Component
public class InspectCartTool implements AgentTool {
    private final AgentCartClient cart;

    public InspectCartTool(AgentCartClient cart) {
        this.cart = cart;
    }

    public String name() {
        return "inspect_current_cart";
    }

    public String description() {
        return "查看当前顾客的购物车，可限定店铺";
    }

    public Map<String, Object> parametersSchema() {
        return Map.of("type", "object", "properties", Map.of("shopId", Map.of("type", "integer")));
    }

    public ToolExecutionResult execute(JsonNode args) {
        var groups = cart.snapshot(shopId(args));
        return new ToolExecutionResult(groups, List.of(), "已查看购物车");
    }
}
