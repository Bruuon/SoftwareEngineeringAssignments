package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;

import elm.api.client.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SearchMenuTool implements AgentTool {
    private static final int MAX_SHOPS = 12;
    private static final int MAX_ITEMS = 20;
    private static final int NAIVE_VECTOR_TOP_K = 15;

    private final AgentMenuClient menu;
    private final EmbeddingPort embedding;
    private final Map<String, float[]> itemVectors = new ConcurrentHashMap<>();

    public SearchMenuTool(AgentMenuClient menu) {
        this(menu, EmbeddingPort.disabled());
    }

    @Autowired
    public SearchMenuTool(AgentMenuClient menu, EmbeddingPort embedding) {
        this.menu = menu;
        this.embedding = embedding == null ? EmbeddingPort.disabled() : embedding;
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

    private record Hit(JsonNode item, int rank) {}

    private record ShopHits(JsonNode shop, List<Hit> hits) {}

    private record NaiveCandidate(JsonNode shop, JsonNode item, String rawText) {}

    private record ScoredItem(JsonNode shop, JsonNode item, double score) {}

    public ToolExecutionResult execute(JsonNode args) {
        String keyword = normalized(args.path("keyword"));
        var exclusions = new ArrayList<String>();
        for (var term : args.path("excludeKeywords")) {
            String text = normalized(term);
            if (!text.isEmpty()) {
                exclusions.add(text);
            }
        }
        BigDecimal maxPrice =
                args.hasNonNull("maxPrice") ? args.get("maxPrice").decimalValue() : null;
        JsonNode snapshot = menu.snapshot(shopId(args));

        if (!keyword.isEmpty() && embedding.configured()) {
            return executeNaiveVectorSearch(
                    snapshot,
                    args.path("keyword").asText("").strip(),
                    exclusions,
                    maxPrice,
                    args.path("freeDeliveryOnly").asBoolean());
        }

        var candidates = new ArrayList<ShopHits>();
        for (var shop : snapshot) {
            if (!shop.path("open").asBoolean()
                    || (args.path("freeDeliveryOnly").asBoolean()
                            && shop.path("deliveryFee").decimalValue().signum() > 0)) {
                continue;
            }
            var hits = new ArrayList<Hit>();
            String shopName = normalized(shop.path("shopName"));
            for (var item : shop.path("items")) {
                if (!available(item)
                        || (maxPrice != null
                                && item.path("price").decimalValue().compareTo(maxPrice) > 0)) {
                    continue;
                }
                int rank = rank(shopName, item, keyword);
                if (rank >= 0
                        && exclusions.stream().noneMatch(term -> rank(shopName, item, term) >= 0)) {
                    hits.add(new Hit(item, rank));
                }
                if (keyword.isEmpty() && hits.size() == MAX_ITEMS) {
                    break;
                }
            }
            if (!hits.isEmpty()) {
                hits.sort(Comparator.comparingInt(Hit::rank));
                candidates.add(new ShopHits(shop, hits));
                if (keyword.isEmpty() && candidates.size() == MAX_SHOPS) {
                    break;
                }
            }
        }

        candidates.sort(Comparator.comparingInt(candidate -> candidate.hits().get(0).rank()));
        var matches = array();
        var cards = new ArrayList<JsonNode>();
        var contexts = new ArrayList<RetrievedContext>();
        for (var candidate : candidates) {
            var shop = candidate.shop();
            ObjectNode result = matches.addObject().setAll((ObjectNode) shop);
            result.remove("items");
            cards.add(result.deepCopy().put("type", "SHOP_JUMP_CARD"));
            var selected = result.putArray("items");
            for (var hit : candidate.hits()) {
                var item = hit.item();
                selected.add(enrichPriceFields(shop, item));
                contexts.add(context(shop, item));
                if (selected.size() == MAX_ITEMS) {
                    break;
                }
            }
            if (matches.size() == MAX_SHOPS) {
                break;
            }
        }
        return new ToolExecutionResult(
                matches, cards, "已检索 " + matches.size() + " 家营业店铺", contexts);
    }

    /** 初代最简菜单向量检索：只拼店名、菜名和原始描述，不设最低相似度阈值，粗放返回前 15 条并按店铺顺序拼装。 */
    private ToolExecutionResult executeNaiveVectorSearch(
            JsonNode snapshot,
            String queryText,
            List<String> exclusions,
            BigDecimal maxPrice,
            boolean freeDeliveryOnly) {
        List<NaiveCandidate> candidates = new ArrayList<>();
        for (var shop : snapshot) {
            if (!shop.path("open").asBoolean()
                    || (freeDeliveryOnly
                            && shop.path("deliveryFee").decimalValue().signum() > 0)) {
                continue;
            }
            String shopNameNorm = normalized(shop.path("shopName"));
            for (var item : shop.path("items")) {
                if (!available(item)
                        || (maxPrice != null
                                && item.path("price").decimalValue().compareTo(maxPrice) > 0)
                        || exclusions.stream()
                                .anyMatch(term -> rank(shopNameNorm, item, term) >= 0)) {
                    continue;
                }
                String rawText =
                        (shop.path("shopName").asText("")
                                        + " "
                                        + item.path("name").asText("")
                                        + " "
                                        + item.path("description").asText(""))
                                .strip();
                candidates.add(new NaiveCandidate(shop, item, rawText));
            }
        }
        if (candidates.isEmpty()) {
            return new ToolExecutionResult(array(), List.of(), "已检索 0 家营业店铺", List.of());
        }

        List<String> uncached =
                candidates.stream()
                        .map(NaiveCandidate::rawText)
                        .distinct()
                        .filter(text -> !itemVectors.containsKey(text))
                        .toList();
        if (!uncached.isEmpty()) {
            List<float[]> embedded = embedding.embed(uncached);
            for (int i = 0; i < uncached.size(); i++) {
                itemVectors.put(uncached.get(i), embedded.get(i));
            }
        }
        float[] queryVec = embedding.embedOne(queryText);

        List<ScoredItem> scored = new ArrayList<>(candidates.size());
        for (NaiveCandidate candidate : candidates) {
            double score =
                    EmbeddingPort.cosineSimilarity(
                            queryVec, itemVectors.get(candidate.rawText()));
            scored.add(new ScoredItem(candidate.shop(), candidate.item(), score));
        }
        scored.sort(Comparator.comparingDouble(ScoredItem::score).reversed());
        List<ScoredItem> top =
                scored.size() > NAIVE_VECTOR_TOP_K
                        ? scored.subList(0, NAIVE_VECTOR_TOP_K)
                        : scored;

        // 初代实现按店铺聚合后再按店内顺序生成 contexts，未做全局跨店证据重排
        Map<JsonNode, List<ScoredItem>> byShop = new LinkedHashMap<>();
        for (var shop : snapshot) {
            for (ScoredItem hit : top) {
                if (hit.shop() == shop) {
                    byShop.computeIfAbsent(shop, ignored -> new ArrayList<>()).add(hit);
                }
            }
        }

        var matches = array();
        var cards = new ArrayList<JsonNode>();
        var contexts = new ArrayList<RetrievedContext>();
        for (var entry : byShop.entrySet()) {
            var shop = entry.getKey();
            ObjectNode result = matches.addObject().setAll((ObjectNode) shop);
            result.remove("items");
            cards.add(result.deepCopy().put("type", "SHOP_JUMP_CARD"));
            var selected = result.putArray("items");
            for (ScoredItem hit : entry.getValue()) {
                selected.add(enrichPriceFields(shop, hit.item()));
                contexts.add(context(shop, hit.item()));
            }
            if (matches.size() == MAX_SHOPS) {
                break;
            }
        }
        return new ToolExecutionResult(
                matches, cards, "已检索 " + matches.size() + " 家营业店铺", contexts);
    }

    private static ObjectNode enrichPriceFields(JsonNode shop, JsonNode item) {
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
        return option;
    }

    private static String normalized(JsonNode value) {
        return value.asText("").strip().toLowerCase(Locale.ROOT);
    }

    /** 数值越小越相关，-1 表示没有字段命中。 */
    private static int rank(String shopName, JsonNode item, String keyword) {
        if (keyword.isEmpty()) {
            return 0;
        }
        String name = normalized(item.path("name"));
        if (name.contains(keyword)) {
            return name.equals(keyword) ? 0 : 1;
        }
        if (normalized(item.path("description")).contains(keyword)) {
            return 2;
        }
        for (var flavor : item.path("flavors")) {
            if (normalized(flavor.path("name")).contains(keyword)
                    || normalized(flavor.path("value")).contains(keyword)) {
                return 2;
            }
        }
        return shopName.contains(keyword) ? 3 : -1;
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
