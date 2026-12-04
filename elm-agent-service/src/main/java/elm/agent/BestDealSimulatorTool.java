package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;

import elm.api.client.*;
import elm.common.exception.ParamException;

import org.springframework.stereotype.Component;

import java.math.*;
import java.util.*;

@Component
public class BestDealSimulatorTool implements AgentTool {
    private final AgentMenuClient menu;
    private final AgentCouponsClient coupons;

    public BestDealSimulatorTool(AgentMenuClient menu, AgentCouponsClient coupons) {
        this.menu = menu;
        this.coupons = coupons;
    }

    public String name() {
        return "simulate_best_deal";
    }

    public String description() {
        return "按真实菜单价格比较红包、配送费和同店凑单方案";
    }

    public Map<String, Object> parametersSchema() {
        return Map.of(
                "type",
                "object",
                "required",
                List.of("shopId", "items"),
                "properties",
                Map.of(
                        "shopId",
                        Map.of("type", "integer"),
                        "items",
                        Map.of(
                                "type",
                                "array",
                                "items",
                                Map.of(
                                        "type",
                                        "object",
                                        "required",
                                        List.of("itemType", "itemId", "quantity"),
                                        "properties",
                                        Map.of(
                                                "itemType",
                                                Map.of("type", "integer"),
                                                "itemId",
                                                Map.of("type", "integer"),
                                                "quantity",
                                                Map.of("type", "integer"),
                                                "dishFlavor",
                                                Map.of("type", "string"))))));
    }

    public ToolExecutionResult execute(JsonNode args) {
        Long id = shopId(args);
        if (id == null || !args.path("items").isArray() || args.path("items").isEmpty()) {
            throw new ParamException("请选择店铺和商品");
        }
        JsonNode shop = null;
        for (var entry : menu.snapshot(id)) {
            if (entry.path("shopId").asLong() == id && entry.path("open").asBoolean()) {
                shop = entry;
            }
        }
        if (shop == null) {
            throw new ParamException("店铺暂不可下单");
        }
        return simulate(shop, coupons.snapshot(id), args.get("items"));
    }

    private ToolExecutionResult simulate(JsonNode shop, JsonNode offers, JsonNode requested) {
        var items = array();
        Map<String, Integer> quantities = new HashMap<>();
        var menuItems = new ArrayList<JsonNode>();
        shop.path("items").forEach(menuItems::add);
        menuItems.removeIf(item -> !SearchMenuTool.available(item));
        for (var line : requested) {
            var item =
                    menuItems.stream()
                            .filter(row -> key(row).equals(key(line)))
                            .findFirst()
                            .orElseThrow(() -> new ParamException("商品已下架或不属于该店铺"));
            int qty = line.path("quantity").asInt();
            int total = quantities.merge(key(line), qty, Math::addExact);
            if (qty < 1 || total > item.path("stock").asInt(Integer.MAX_VALUE)) {
                throw new ParamException("数量无效或库存不足");
            }
            ObjectNode selected = item.deepCopy();
            selected.put("quantity", qty);
            selected.set("dishFlavor", line.get("dishFlavor"));
            items.add(selected);
        }
        ObjectNode original = quote(shop, offers, items);
        var data = original.deepCopy();
        BigDecimal shortBy = original.path("shortAmount").decimalValue();
        var suggestions = data.putArray("suggestions");
        menuItems.removeIf(
                item ->
                        quantities.getOrDefault(key(item), 0)
                                >= item.path("stock").asInt(Integer.MAX_VALUE));
        menuItems.sort(
                Comparator.comparing(
                        item -> item.path("price").decimalValue().subtract(shortBy).abs()));
        if (shortBy.signum() > 0) {
            menuItems.stream().limit(2).forEach(suggestions::add);
        }
        ObjectNode best = original;
        for (var extra : menuItems) {
            ArrayNode extended = items.deepCopy();
            extended.add(((ObjectNode) extra.deepCopy()).put("quantity", 1));
            var alternative = quote(shop, offers, extended);
            if (alternative.path("shortAmount").decimalValue().signum() == 0
                    && (best.path("shortAmount").decimalValue().signum() > 0
                            || alternative
                                            .path("payableAmount")
                                            .decimalValue()
                                            .compareTo(best.path("payableAmount").decimalValue())
                                    < 0)) {
                best = alternative;
            }
        }
        data.set("bestBundle", best);
        List<JsonNode> cards = new ArrayList<>();
        if (best.path("shortAmount").decimalValue().signum() == 0) {
            cards.add(
                    best.deepCopy()
                            .put(
                                    "type",
                                    best.path("items").size() == 1 ? "DISH_CARD" : "BUNDLE_CARD"));
            if (best.has("claim")) {
                cards.add(
                        ((ObjectNode) best.get("claim").deepCopy())
                                .put("type", "COUPON_CLAIM_CARD"));
            }
        }
        return new ToolExecutionResult(data, cards, "已比较现有红包、可领红包和同店凑单方案");
    }

    private static String key(JsonNode item) {
        return item.path("itemType").asText() + "/" + item.path("itemId").asText();
    }

    private ObjectNode quote(JsonNode shop, JsonNode offers, ArrayNode items) {
        BigDecimal subtotal = BigDecimal.ZERO;
        Map<Long, BigDecimal> categories = new HashMap<>();
        for (JsonNode line : items) {
            BigDecimal value =
                    line.path("price")
                            .decimalValue()
                            .multiply(BigDecimal.valueOf(line.path("quantity").asInt()));
            subtotal = subtotal.add(value);
            categories.merge(line.path("categoryId").asLong(), value, BigDecimal::add);
        }
        BigDecimal fee = shop.path("deliveryFee").decimalValue();
        BigDecimal best = BigDecimal.ZERO;
        var result =
                object().put("shopId", shop.path("shopId").asLong())
                        .put("shopName", shop.path("shopName").asText())
                        .put("originalAmount", subtotal.add(fee))
                        .put(
                                "shortAmount",
                                shop.path("minOrderAmount")
                                        .decimalValue()
                                        .subtract(subtotal)
                                        .max(BigDecimal.ZERO));
        result.set("items", items);
        for (String source : List.of("owned", "claimable")) {
            for (var offer : offers.path(source)) {
                BigDecimal base =
                        "CATEGORY".equals(offer.path("kind").asText())
                                ? categories.getOrDefault(
                                        offer.path("categoryId").asLong(), BigDecimal.ZERO)
                                : subtotal;
                if (base.compareTo(offer.path("threshold").decimalValue()) < 0) {
                    continue;
                }
                BigDecimal amount = offer.path("amount").decimalValue();
                BigDecimal saving =
                        switch (offer.path("kind").asText()) {
                            case "FREE_DELIVERY" -> amount.signum() > 0 ? fee.min(amount) : fee;
                            case "DISCOUNT" ->
                                    base.multiply(
                                                    BigDecimal.ONE.subtract(
                                                            offer.path("rate").decimalValue()))
                                            .setScale(2, RoundingMode.DOWN)
                                            .min(
                                                    offer.hasNonNull("maxDiscount")
                                                            ? offer.get("maxDiscount")
                                                                    .decimalValue()
                                                            : base);
                            default -> base.min(amount);
                        };
                if (saving.compareTo(best) > 0) {
                    best = saving;
                    result.set("coupon", offer);
                    if ("claimable".equals(source)) {
                        result.set("claim", offer);
                    }
                }
            }
        }
        return result.put("payableAmount", subtotal.add(fee).subtract(best));
    }
}
