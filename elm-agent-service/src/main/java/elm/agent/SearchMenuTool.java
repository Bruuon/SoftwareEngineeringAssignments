package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;

import elm.api.client.*;

import org.springframework.stereotype.Component;

import java.math.*;
import java.util.*;

@Component
public class SearchMenuTool implements AgentTool {
    private final AgentMenuClient menu;

    public SearchMenuTool(AgentMenuClient menu) {
        this.menu = menu;
    }

    public String name() {
        return "search_shops_and_menu";
    }

    public String description() {
        return "按店铺、口味、忌口、预算或免配送费条件查询营业菜单";
    }

    public Map<String, Object> parametersSchema() {
        return Map.of(
                "type",
                "object",
                "properties",
                Map.of(
                        "shopId",
                        Map.of("type", "integer"),
                        "keyword",
                        Map.of("type", "string"),
                        "maxPrice",
                        Map.of("type", "number"),
                        "excludeKeywords",
                        Map.of("type", "array", "items", Map.of("type", "string")),
                        "freeDeliveryOnly",
                        Map.of("type", "boolean")));
    }

    public boolean retrieval() {
        return true;
    }

    public ToolExecutionResult execute(JsonNode args) {
        var matches = array();
        var cards = new ArrayList<JsonNode>();
        var contexts = new ArrayList<RetrievedContext>();
        String keyword = args.path("keyword").asText("").strip().toLowerCase(Locale.ROOT);
        for (var shop : menu.snapshot(shopId(args))) {
            if (!shop.path("open").asBoolean()
                    || (args.path("freeDeliveryOnly").asBoolean()
                            && shop.path("deliveryFee").decimalValue().signum() > 0)) {
                continue;
            }
            ObjectNode result = shop.deepCopy();
            var selected = result.putArray("items");
            for (var item : shop.path("items")) {
                String label =
                        (shop.path("shopName").asText()
                                        + item.path("name").asText()
                                        + item.path("description").asText()
                                        + item.path("flavors"))
                                .toLowerCase(Locale.ROOT);
                boolean excluded = false;
                for (var term : args.path("excludeKeywords")) {
                    excluded |=
                            !term.asText().isBlank()
                                    && label.contains(term.asText().toLowerCase(Locale.ROOT));
                }
                if (available(item)
                        && label.contains(keyword)
                        && !excluded
                        && (!args.hasNonNull("maxPrice")
                                || item.path("price")
                                                .decimalValue()
                                                .compareTo(args.get("maxPrice").decimalValue())
                                        <= 0)) {
                    ObjectNode option = item.deepCopy();
                    BigDecimal price = item.path("price").decimalValue();
                    BigDecimal shortfall =
                            shop.path("minOrderAmount")
                                    .decimalValue()
                                    .subtract(price)
                                    .max(BigDecimal.ZERO);
                    option.put("shortOfMinimumForOne", shortfall);
                    if (shortfall.signum() == 0) {
                        option.put(
                                "singlePortionDeliveredPrice",
                                price.add(shop.path("deliveryFee").decimalValue()));
                    }
                    selected.add(option);
                    contexts.add(context(shop, item));
                }
                if (selected.size() == 20) {
                    break;
                }
            }
            if (!selected.isEmpty()) {
                matches.add(result);
                ObjectNode card = result.deepCopy();
                card.remove("items");
                cards.add(card.put("type", "SHOP_JUMP_CARD"));
            }
            if (matches.size() == 12) {
                break;
            }
        }
        return new ToolExecutionResult(
                matches, cards, "已检索 " + matches.size() + " 家营业店铺", contexts);
    }

    /** 把一条命中的商品写成评测可读的证据文本，id 区分菜品和套餐。 */
    static RetrievedContext context(JsonNode shop, JsonNode item) {
        boolean setmeal = item.path("itemType").asInt(1) == 2;
        String id = (setmeal ? "setmeal:" : "dish:") + item.path("itemId").asText();
        var text =
                new StringBuilder()
                        .append("店铺：")
                        .append(shop.path("shopName").asText())
                        .append("（起送价 ")
                        .append(shop.path("minOrderAmount").asText("0"))
                        .append(" 元，配送费 ")
                        .append(shop.path("deliveryFee").asText("0"))
                        .append(" 元）；")
                        .append(setmeal ? "套餐：" : "菜品：")
                        .append(item.path("name").asText())
                        .append("，价格 ")
                        .append(item.path("price").asText())
                        .append(" 元");
        String description = item.path("description").asText("");
        if (!description.isBlank()) {
            text.append("；描述：").append(description);
        }
        for (var flavor : item.path("flavors")) {
            text.append("；")
                    .append(flavor.path("name").asText())
                    .append("可选")
                    .append(flavor.path("value").asText());
        }
        return new RetrievedContext(id, text.toString());
    }

    static boolean available(JsonNode item) {
        return item.path("onSale").asBoolean(true)
                && (!item.hasNonNull("stock") || item.path("stock").asInt() > 0);
    }
}
