package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;

import elm.api.client.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SearchMenuTool implements AgentTool {
    private static final Logger LOG = LoggerFactory.getLogger(SearchMenuTool.class);
    private static final int MAX_SHOPS = 12;
    private static final int MAX_ITEMS = 20;
    private static final int DEFAULT_VECTOR_TOP_K = 5;
    private static final int RERANK_POOL_SIZE = 12;
    private static final int RRF_K = 20;
    private static final int MAX_CACHE_ENTRIES = 4096;
    private static final double MIN_VECTOR_SIMILARITY = 0.30;
    private static final double MIN_RERANK_SCORE = 0.30;
    private static final double RELATIVE_RERANK_RATIO = 0.55;

    private final AgentMenuClient menu;
    private final EmbeddingPort embedding;
    private final RerankPort rerank;
    private final Map<String, CachedItemVector> itemVectorCache = new ConcurrentHashMap<>();

    private record CachedItemVector(String semanticText, float[] vector) {}

    private record Hit(JsonNode item, int rank) {}

    private record ShopHits(JsonNode shop, List<Hit> hits) {}

    private record VectorCandidate(
            JsonNode shop, JsonNode item, String cacheKey, String semanticText, String shopName) {}

    public SearchMenuTool(AgentMenuClient menu) {
        this(menu, EmbeddingPort.disabled(), RerankPort.disabled());
    }

    public SearchMenuTool(AgentMenuClient menu, EmbeddingPort embedding) {
        this(menu, embedding, RerankPort.disabled());
    }

    @Autowired
    public SearchMenuTool(AgentMenuClient menu, EmbeddingPort embedding, RerankPort rerank) {
        this.menu = menu;
        this.embedding = embedding == null ? EmbeddingPort.disabled() : embedding;
        this.rerank = rerank == null ? RerankPort.disabled() : rerank;
    }

    @Override
    public String name() {
        return "search_shops_and_menu";
    }

    @Override
    public String description() {
        return "按店铺、菜名或自然语言口味场景（如减脂高蛋白、清淡、下饭川菜、晚上撸串、解腻饮品）、忌口、预算或免配送费条件检索营业菜单";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        return Map.of(
                "type",
                "object",
                "properties",
                Map.of(
                        "shopId",
                        Map.of("type", "integer"),
                        "keyword",
                        Map.of(
                                "type",
                                "string",
                                "description",
                                "菜品名称、口味偏好或用餐场景描述，支持自然语言向量语义检索"),
                        "maxPrice",
                        Map.of("type", "number"),
                        "excludeKeywords",
                        Map.of("type", "array", "items", Map.of("type", "string")),
                        "freeDeliveryOnly",
                        Map.of("type", "boolean")));
    }

    @Override
    public boolean retrieval() {
        return true;
    }

    @Override
    public ToolExecutionResult execute(JsonNode args) {
        String rawQuery =
                !args.path("query").asText("").isBlank()
                        ? args.path("query").asText("")
                        : args.path("keyword").asText("");
        String keyword = rawQuery.strip().toLowerCase(Locale.ROOT);
        var exclusions = parseExclusions(args);
        BigDecimal maxPrice =
                args.hasNonNull("maxPrice") ? args.get("maxPrice").decimalValue() : null;
        boolean freeDeliveryOnly = args.path("freeDeliveryOnly").asBoolean();
        JsonNode snapshot = menu.snapshot(shopId(args));

        if (!keyword.isEmpty() && embedding.configured()) {
            try {
                int topK =
                        Math.max(
                                1,
                                Math.min(
                                        MAX_ITEMS,
                                        args.path("topK").asInt(DEFAULT_VECTOR_TOP_K)));
                return executeHybridSearch(
                        snapshot, rawQuery.strip(), keyword, exclusions, maxPrice, freeDeliveryOnly, topK);
            } catch (RuntimeException failure) {
                LOG.warn("菜单混合语义检索失败，降级为关键词字段检索: {}", failure.getMessage());
            }
        }
        return executeLexicalSearch(snapshot, keyword, exclusions, maxPrice, freeDeliveryOnly);
    }

    private ToolExecutionResult executeHybridSearch(
            JsonNode snapshot,
            String queryText,
            String normalizedKeyword,
            List<String> exclusions,
            BigDecimal maxPrice,
            boolean freeDeliveryOnly,
            int topK) {
        List<VectorCandidate> candidates = new ArrayList<>();
        for (var shop : snapshot) {
            if (!eligibleShop(shop, freeDeliveryOnly)) {
                continue;
            }
            String shopName = normalized(shop.path("shopName"));
            String shopKey = shop.path("shopId").asText("0");
            for (var item : shop.path("items")) {
                if (!eligibleItem(shopName, item, maxPrice, exclusions)) {
                    continue;
                }
                String itemKey =
                        shopKey
                                + ":"
                                + item.path("itemType").asInt(1)
                                + ":"
                                + item.path("itemId").asText();
                candidates.add(
                        new VectorCandidate(
                                shop, item, itemKey, semanticText(shop, item), shopName));
            }
        }
        if (candidates.isEmpty()) {
            return new ToolExecutionResult(array(), List.of(), "已检索 0 家营业店铺", List.of());
        }

        ensureItemVectorsCached(candidates);
        float[] queryVector = embedding.embedOne(queryText);

        int count = candidates.size();
        double[] vectorSims = new double[count];
        List<Integer> vectorOrder = new ArrayList<>();
        Set<Integer> vectorHitSet = new HashSet<>();
        for (int i = 0; i < count; i++) {
            CachedItemVector cached = itemVectorCache.get(candidates.get(i).cacheKey());
            if (cached == null) {
                continue;
            }
            double similarity = EmbeddingPort.cosineSimilarity(queryVector, cached.vector());
            vectorSims[i] = similarity;
            if (similarity >= MIN_VECTOR_SIMILARITY) {
                vectorOrder.add(i);
                vectorHitSet.add(i);
            }
        }
        vectorOrder.sort(Comparator.comparingDouble((Integer idx) -> vectorSims[idx]).reversed());

        List<String> semanticTexts = candidates.stream().map(VectorCandidate::semanticText).toList();
        List<HybridTextScorer.LexicalMatch> bm25 = HybridTextScorer.scoreBm25(queryText, semanticTexts);
        double[] lexicalScores = new double[count];
        List<Integer> lexicalOrder = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            VectorCandidate candidate = candidates.get(i);
            int exactFieldRank = rank(candidate.shopName(), candidate.item(), normalizedKeyword);
            HybridTextScorer.LexicalMatch bm25Match = bm25.get(i);
            double score = 0.0;
            if (exactFieldRank >= 0) {
                score = (4 - exactFieldRank) * 2.5 + bm25Match.score();
            } else if (bm25Match.score() > 0.0
                    && (vectorHitSet.contains(i) || bm25Match.matchedTerms() >= 2)) {
                score = bm25Match.score();
            }
            lexicalScores[i] = score;
            if (score > 0.0) {
                lexicalOrder.add(i);
            }
        }
        lexicalOrder.sort(Comparator.comparingDouble((Integer idx) -> lexicalScores[idx]).reversed());

        Map<Integer, Double> rrf = HybridTextScorer.rrfScores(vectorOrder, lexicalOrder, RRF_K);
        List<Integer> fusedOrder = new ArrayList<>(rrf.keySet());
        fusedOrder.sort(
                Comparator.comparingDouble((Integer idx) -> rrf.get(idx))
                        .reversed()
                        .thenComparing(
                                Comparator.comparingDouble((Integer idx) -> vectorSims[idx])
                                        .reversed())
                        .thenComparing(
                                Comparator.comparingDouble((Integer idx) -> lexicalScores[idx])
                                        .reversed()));

        int poolLimit = Math.min(Math.max(topK, RERANK_POOL_SIZE), fusedOrder.size());
        List<Integer> poolIndices = fusedOrder.subList(0, poolLimit);
        List<Integer> selectedIndices = applyMenuRerank(queryText, candidates, poolIndices, topK);

        // 检索证据严格按精排最终相关性从高到低输出，保证跨店最相关的前 K 道商品排在最前。
        List<RetrievedContext> contexts = new ArrayList<>(selectedIndices.size());
        Map<JsonNode, List<JsonNode>> groupedByShop = new LinkedHashMap<>();
        for (int idx : selectedIndices) {
            VectorCandidate hit = candidates.get(idx);
            contexts.add(context(hit.shop(), hit.item()));
            groupedByShop
                    .computeIfAbsent(hit.shop(), ignored -> new ArrayList<>())
                    .add(hit.item());
        }

        var matches = array();
        var cards = new ArrayList<JsonNode>();
        for (var entry : groupedByShop.entrySet()) {
            appendShopResult(matches, cards, entry.getKey(), entry.getValue());
            if (matches.size() == MAX_SHOPS) {
                break;
            }
        }
        int openShopCount = matches.size();
        appendClosedShopNotices(matches, snapshot, normalizedKeyword);
        return new ToolExecutionResult(
                matches, cards, "已检索 " + openShopCount + " 家营业店铺", contexts);
    }

    private List<Integer> applyMenuRerank(
            String queryText,
            List<VectorCandidate> candidates,
            List<Integer> poolIndices,
            int topK) {
        if (poolIndices.isEmpty()) {
            return List.of();
        }
        if (!rerank.configured()) {
            return poolIndices.subList(0, Math.min(topK, poolIndices.size()));
        }
        List<String> poolTexts =
                poolIndices.stream().map(idx -> candidates.get(idx).semanticText()).toList();
        try {
            List<RerankPort.RankedDocument> ranked =
                    rerank.rerank(queryText, poolTexts, Math.min(topK, poolTexts.size()));
            if (ranked.isEmpty()) {
                return List.of();
            }
            double topScore = ranked.get(0).score();
            if (topScore < MIN_RERANK_SCORE) {
                return List.of();
            }
            double minAllowed = Math.max(MIN_RERANK_SCORE, topScore * RELATIVE_RERANK_RATIO);
            List<Integer> pruned = new ArrayList<>(ranked.size());
            for (RerankPort.RankedDocument doc : ranked) {
                if (doc.score() >= minAllowed) {
                    pruned.add(poolIndices.get(doc.index()));
                }
                if (pruned.size() == topK) {
                    break;
                }
            }
            return pruned;
        } catch (RuntimeException failure) {
            LOG.warn("菜单重排序精排失败，回退至混合检索 RRF 排序: {}", failure.getMessage());
            return poolIndices.subList(0, Math.min(topK, poolIndices.size()));
        }
    }

    private void ensureItemVectorsCached(List<VectorCandidate> candidates) {
        if (itemVectorCache.size() > MAX_CACHE_ENTRIES) {
            itemVectorCache.clear();
        }
        List<VectorCandidate> missing = new ArrayList<>();
        List<String> missingTexts = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (VectorCandidate candidate : candidates) {
            if (!seenKeys.add(candidate.cacheKey())) {
                continue;
            }
            CachedItemVector cached = itemVectorCache.get(candidate.cacheKey());
            if (cached == null || !cached.semanticText().equals(candidate.semanticText())) {
                missing.add(candidate);
                missingTexts.add(candidate.semanticText());
            }
        }
        if (missing.isEmpty()) {
            return;
        }
        List<float[]> vectors = embedding.embed(missingTexts);
        for (int i = 0; i < missing.size(); i++) {
            VectorCandidate candidate = missing.get(i);
            itemVectorCache.put(
                    candidate.cacheKey(),
                    new CachedItemVector(candidate.semanticText(), vectors.get(i)));
        }
    }

    private ToolExecutionResult executeLexicalSearch(
            JsonNode snapshot,
            String keyword,
            List<String> exclusions,
            BigDecimal maxPrice,
            boolean freeDeliveryOnly) {
        var candidates = new ArrayList<ShopHits>();
        for (var shop : snapshot) {
            if (!eligibleShop(shop, freeDeliveryOnly)) {
                continue;
            }
            var hits = new ArrayList<Hit>();
            String shopName = normalized(shop.path("shopName"));
            for (var item : shop.path("items")) {
                if (!eligibleItem(shopName, item, maxPrice, exclusions)) {
                    continue;
                }
                int rank = rank(shopName, item, keyword);
                if (rank >= 0) {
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

        // 店铺按店内最佳匹配排序，同分沿用菜单顺序。截断后再生成卡片和证据。
        candidates.sort(Comparator.comparingInt(candidate -> candidate.hits().get(0).rank()));
        var matches = array();
        var cards = new ArrayList<JsonNode>();
        var contexts = new ArrayList<RetrievedContext>();
        for (var candidate : candidates) {
            var shop = candidate.shop();
            List<JsonNode> items = new ArrayList<>();
            for (var hit : candidate.hits()) {
                items.add(hit.item());
                contexts.add(context(shop, hit.item()));
                if (items.size() == MAX_ITEMS) {
                    break;
                }
            }
            appendShopResult(matches, cards, shop, items);
            if (matches.size() == MAX_SHOPS) {
                break;
            }
        }
        int openShopCount = matches.size();
        appendClosedShopNotices(matches, snapshot, keyword);
        return new ToolExecutionResult(
                matches, cards, "已检索 " + openShopCount + " 家营业店铺", contexts);
    }

    /** 若查询命中了临时闭店的店铺名或店内商品名，向模型补充闭店状态提示，避免误判为“店铺不存在”。 */
    private static void appendClosedShopNotices(
            ArrayNode matches, JsonNode snapshot, String normalizedKeyword) {
        if (normalizedKeyword == null || normalizedKeyword.isEmpty()) {
            return;
        }
        Set<String> queryTokens = new HashSet<>(HybridTextScorer.tokenize(normalizedKeyword));
        for (var shop : snapshot) {
            if (shop.path("open").asBoolean()) {
                continue;
            }
            String rawShopName = shop.path("shopName").asText("").strip();
            if (rawShopName.isEmpty()) {
                continue;
            }
            String shopNameLower = rawShopName.toLowerCase(Locale.ROOT);
            boolean matched =
                    normalizedKeyword.contains(shopNameLower)
                            || shopNameLower.contains(normalizedKeyword);
            if (!matched && !queryTokens.isEmpty()) {
                for (var item : shop.path("items")) {
                    String itemName = normalized(item.path("name"));
                    if (!itemName.isEmpty()
                            && (normalizedKeyword.contains(itemName)
                                    || itemName.contains(normalizedKeyword))) {
                        matched = true;
                        break;
                    }
                }
            }
            if (matched) {
                matches.addObject()
                        .put("closedShopNotice", true)
                        .put("shopName", rawShopName)
                        .put("open", false)
                        .put("status", "临时闭店，当前暂不可下单");
            }
        }
    }

    private static void appendShopResult(
            ArrayNode matches, List<JsonNode> cards, JsonNode shop, List<JsonNode> items) {
        ObjectNode result = matches.addObject().setAll((ObjectNode) shop);
        result.remove("items");
        cards.add(result.deepCopy().put("type", "SHOP_JUMP_CARD"));
        var selected = result.putArray("items");
        for (var item : items) {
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
            if (selected.size() == MAX_ITEMS) {
                break;
            }
        }
    }

    private static List<String> parseExclusions(JsonNode args) {
        var exclusions = new ArrayList<String>();
        for (var term : args.path("excludeKeywords")) {
            String text = normalized(term);
            if (!text.isEmpty()) {
                exclusions.add(text);
            }
        }
        return exclusions;
    }

    private static boolean eligibleShop(JsonNode shop, boolean freeDeliveryOnly) {
        return shop.path("open").asBoolean()
                && (!freeDeliveryOnly || shop.path("deliveryFee").decimalValue().signum() <= 0);
    }

    private static boolean eligibleItem(
            String shopName, JsonNode item, BigDecimal maxPrice, List<String> exclusions) {
        return available(item)
                && (maxPrice == null || item.path("price").decimalValue().compareTo(maxPrice) <= 0)
                && exclusions.stream().noneMatch(term -> rank(shopName, item, term) >= 0);
    }

    private static String normalized(JsonNode value) {
        return value.asText("").strip().toLowerCase(Locale.ROOT);
    }

    /** 构造供文本向量模型编码的商品语义描述，聚焦菜名、分类、店铺特色、食材描述、套餐构成与口味。 */
    static String semanticText(JsonNode shop, JsonNode item) {
        boolean setmeal = item.path("itemType").asInt(1) == 2;
        var builder =
                new StringBuilder()
                        .append(setmeal ? "套餐：" : "菜品：")
                        .append(item.path("name").asText());
        String categoryName = item.path("categoryName").asText("");
        if (!categoryName.isBlank()) {
            builder.append("｜分类：").append(categoryName);
        }
        String shopName = shop.path("shopName").asText("");
        if (!shopName.isBlank()) {
            builder.append("｜店铺：").append(shopName);
            String shopDescription = shop.path("shopDescription").asText("");
            if (!shopDescription.isBlank()) {
                builder.append("（").append(shopDescription).append("）");
            }
        }
        String description = item.path("description").asText("");
        if (!description.isBlank()) {
            builder.append("｜描述：").append(description);
        }
        String included = formatIncludedDishes(item.path("dishes"));
        if (!included.isEmpty()) {
            builder.append("｜包含菜品：").append(included);
        }
        var flavors = item.path("flavors");
        if (flavors.isArray() && !flavors.isEmpty()) {
            builder.append("｜口味：");
            boolean first = true;
            for (var flavor : flavors) {
                if (!first) {
                    builder.append("；");
                }
                builder.append(flavor.path("name").asText())
                        .append("可选")
                        .append(flavor.path("value").asText());
                first = false;
            }
        }
        return builder.toString();
    }

    private static String formatIncludedDishes(JsonNode dishes) {
        if (!dishes.isArray() || dishes.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (var dish : dishes) {
            String dishName = dish.path("dishName").asText("");
            if (!dishName.isBlank()) {
                int copies = dish.path("copies").asInt(1);
                parts.add(dishName + "×" + copies);
            }
        }
        return String.join("、", parts);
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
        if (normalized(item.path("description")).contains(keyword)
                || normalized(item.path("categoryName")).contains(keyword)) {
            return 2;
        }
        for (var dish : item.path("dishes")) {
            if (normalized(dish.path("dishName")).contains(keyword)) {
                return 2;
            }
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
        String categoryName = item.path("categoryName").asText("");
        if (!categoryName.isBlank()) {
            text.append("，分类：").append(categoryName);
        }
        String description = item.path("description").asText("");
        if (!description.isBlank()) {
            text.append("；描述：").append(description);
        }
        String included = formatIncludedDishes(item.path("dishes"));
        if (!included.isEmpty()) {
            text.append("；包含菜品：").append(included);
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
