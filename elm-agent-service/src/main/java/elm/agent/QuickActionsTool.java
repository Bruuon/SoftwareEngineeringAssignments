package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;

import elm.api.client.*;

import org.springframework.stereotype.Component;

import java.math.*;
import java.util.*;

@Component
public class QuickActionsTool implements AgentTool {

    public QuickActionsTool() {}

    public String name() {
        return "propose_quick_actions";
    }

    public String description() {
        return "使用已查到的菜品、店铺或券制作推荐卡片，由顾客确认操作";
    }

    public Map<String, Object> parametersSchema() {
        return Map.of(
                "type",
                "object",
                "properties",
                Map.of(
                        "cards",
                        Map.of(
                                "type",
                                "array",
                                "items",
                                Map.of("type", "object", "description", "保留之前查询的卡片数据及 type 字段"))));
    }

    public ToolExecutionResult execute(JsonNode args) {
        List<JsonNode> cards = new ArrayList<>();
        for (var card : args.path("cards")) {
            if (Set.of("DISH_CARD", "BUNDLE_CARD", "SHOP_JUMP_CARD", "COUPON_CLAIM_CARD")
                    .contains(card.path("type").asText())) {
                cards.add(card);
            }
        }
        return new ToolExecutionResult(JSON.valueToTree(cards), cards, "已整理推荐卡片");
    }
}
