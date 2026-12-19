package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class PlatformRulesTool implements AgentTool {
    private static final Logger LOG = LoggerFactory.getLogger(PlatformRulesTool.class);
    private static final String KNOWLEDGE_RESOURCE = "knowledge/platform-rules.md";
    private static final double MIN_VECTOR_SIMILARITY = 0.50;
    private static final double MIN_RERANK_SCORE = 0.35;
    private static final double RELATIVE_RERANK_RATIO = 0.60;
    private static final int RERANK_POOL_SIZE = 6;
    private static final int RRF_K = 20;
    private static final int DEFAULT_TOP_K = 3;
    private static final int MAX_TOP_K = 5;

    private final EmbeddingPort embedding;
    private final RerankPort rerank;
    private final List<RuleChunk> chunks;
    private final Set<String> supportedTopics;
    private volatile List<float[]> cachedChunkVectors;

    public PlatformRulesTool() {
        this(EmbeddingPort.disabled(), RerankPort.disabled());
    }

    public PlatformRulesTool(EmbeddingPort embedding) {
        this(embedding, RerankPort.disabled());
    }

    @Autowired
    public PlatformRulesTool(EmbeddingPort embedding, RerankPort rerank) {
        this(embedding, rerank, new MarkdownRuleChunker().chunkResource(KNOWLEDGE_RESOURCE));
    }

    public PlatformRulesTool(EmbeddingPort embedding, List<RuleChunk> chunks) {
        this(embedding, RerankPort.disabled(), chunks);
    }

    public PlatformRulesTool(EmbeddingPort embedding, RerankPort rerank, List<RuleChunk> chunks) {
        this.embedding = embedding == null ? EmbeddingPort.disabled() : embedding;
        this.rerank = rerank == null ? RerankPort.disabled() : rerank;
        this.chunks = List.copyOf(chunks);
        var topics = new LinkedHashSet<String>();
        for (RuleChunk chunk : this.chunks) {
            topics.add(chunk.topic());
        }
        this.supportedTopics = Set.copyOf(topics);
    }

    @Override
    public String name() {
        return "lookup_platform_rules";
    }

    @Override
    public String description() {
        return "检索平台通用规则知识库（支持传入自然语言问题 query 做语义向量检索，也支持按 topic 主题标识精确查询）。"
                + "涵盖：起送价是否包含配送费（minimum_order）、红包与起送门槛（coupon_minimum_order）、"
                + "应付金额计算（payable_amount）、红包叠加限制（coupon_stacking）、"
                + "配送费抵扣与免配送费券（free_delivery）、品类券门槛（category_coupon）、"
                + "折扣券计算与封顶（discount_coupon）、红包与积分同用抵扣顺序（coupon_and_points）、"
                + "钱包充值赠金（wallet_recharge）、钱包提现手续费及赠金收回（wallet_withdrawal）、"
                + "VIP 透支免息期与计息还款（wallet_overdraft）、钱包付款扣款顺序（wallet_payment）、"
                + "订单取消条件与退回规则（order_cancel）、可膨胀红包随机与任务增幅（coupon_inflation）、"
                + "新人红包过期回归补发（coupon_recall）。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        return Map.of(
                "type",
                "object",
                "properties",
                Map.of(
                        "query",
                        Map.of(
                                "type",
                                "string",
                                "description",
                                "自然语言规则问题，例如'VIP透支利息怎么算'、'运费能凑起送价吗'"),
                        "topic",
                        Map.of(
                                "type",
                                "string",
                                "enum",
                                supportedTopics,
                                "description",
                                "可选的规则主题标识"),
                        "topK",
                        Map.of(
                                "type",
                                "integer",
                                "description",
                                "语义检索最多返回的规则切片条数，默认 3")));
    }

    @Override
    public boolean retrieval() {
        return true;
    }

    @Override
    public ToolExecutionResult execute(JsonNode args) {
        String topic = args.path("topic").asText("").strip();
        String query = args.path("query").asText("").strip();
        int topK = Math.max(1, Math.min(MAX_TOP_K, args.path("topK").asInt(DEFAULT_TOP_K)));

        if (!topic.isEmpty() && query.isEmpty()) {
            List<RuleChunk> exact =
                    chunks.stream().filter(chunk -> topic.equals(chunk.topic())).toList();
            return buildResult(exact);
        }

        if (query.isEmpty()) {
            return notFound();
        }

        if (embedding.configured()) {
            try {
                return buildResult(hybridSearch(query, topic, topK));
            } catch (RuntimeException failure) {
                LOG.warn("平台规则混合检索失败，降级为词面匹配: {}", failure.getMessage());
            }
        }
        return buildResult(lexicalSearch(query, topic, topK));
    }

    private List<RuleChunk> hybridSearch(String query, String topicFilter, int topK) {
        List<float[]> vectors = ensureChunkVectors();
        float[] queryVector = embedding.embedOne(query);

        List<Integer> scopedGlobalIndices = new ArrayList<>();
        List<String> scopedTexts = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            RuleChunk chunk = chunks.get(i);
            if (!topicFilter.isEmpty() && !topicFilter.equals(chunk.topic())) {
                continue;
            }
            scopedGlobalIndices.add(i);
            scopedTexts.add(chunk.contextualText());
        }
        if (scopedGlobalIndices.isEmpty()) {
            return List.of();
        }

        int count = scopedGlobalIndices.size();
        double[] vectorSims = new double[count];
        List<Integer> vectorOrder = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double similarity =
                    EmbeddingPort.cosineSimilarity(
                            queryVector, vectors.get(scopedGlobalIndices.get(i)));
            vectorSims[i] = similarity;
            if (similarity >= MIN_VECTOR_SIMILARITY) {
                vectorOrder.add(i);
            }
        }
        vectorOrder.sort(Comparator.comparingDouble((Integer idx) -> vectorSims[idx]).reversed());

        List<HybridTextScorer.LexicalMatch> bm25 = HybridTextScorer.scoreBm25(query, scopedTexts);
        List<Integer> lexicalOrder = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (bm25.get(i).matchedTerms() >= 2 && bm25.get(i).score() > 0.0) {
                lexicalOrder.add(i);
            }
        }
        lexicalOrder.sort(
                Comparator.comparingDouble((Integer idx) -> bm25.get(idx).score()).reversed());

        Map<Integer, Double> rrf = HybridTextScorer.rrfScores(vectorOrder, lexicalOrder, RRF_K);
        List<Integer> fusedOrder = new ArrayList<>(rrf.keySet());
        fusedOrder.sort(
                Comparator.comparingDouble((Integer idx) -> rrf.get(idx))
                        .reversed()
                        .thenComparing(
                                Comparator.comparingDouble((Integer idx) -> vectorSims[idx])
                                        .reversed())
                        .thenComparing(
                                Comparator.comparingDouble((Integer idx) -> bm25.get(idx).score())
                                        .reversed()));
        if (fusedOrder.isEmpty()) {
            return List.of();
        }

        int poolLimit = Math.min(Math.max(topK, RERANK_POOL_SIZE), fusedOrder.size());
        List<Integer> poolIndices = fusedOrder.subList(0, poolLimit);
        List<Integer> selected = applyRuleRerank(query, scopedTexts, poolIndices, topK);
        return selected.stream()
                .map(localIdx -> chunks.get(scopedGlobalIndices.get(localIdx)))
                .toList();
    }

    private List<Integer> applyRuleRerank(
            String query, List<String> scopedTexts, List<Integer> poolIndices, int topK) {
        if (!rerank.configured()) {
            return poolIndices.subList(0, Math.min(topK, poolIndices.size()));
        }
        List<String> poolTexts = poolIndices.stream().map(scopedTexts::get).toList();
        try {
            List<RerankPort.RankedDocument> ranked =
                    rerank.rerank(query, poolTexts, Math.min(topK, poolTexts.size()));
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
            LOG.warn("平台规则重排序精排失败，回退至混合检索 RRF 排序: {}", failure.getMessage());
            return poolIndices.subList(0, Math.min(topK, poolIndices.size()));
        }
    }

    private List<float[]> ensureChunkVectors() {
        List<float[]> existing = cachedChunkVectors;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (cachedChunkVectors == null) {
                List<String> texts =
                        chunks.stream().map(RuleChunk::contextualText).toList();
                cachedChunkVectors = embedding.embed(texts);
            }
            return cachedChunkVectors;
        }
    }

    private List<RuleChunk> lexicalSearch(String query, String topicFilter, int topK) {
        Set<String> queryGrams = bigrams(query);
        if (queryGrams.isEmpty()) {
            return List.of();
        }
        record LexicalHit(RuleChunk chunk, int overlap) {}
        List<LexicalHit> hits = new ArrayList<>();
        for (RuleChunk chunk : chunks) {
            if (!topicFilter.isEmpty() && !topicFilter.equals(chunk.topic())) {
                continue;
            }
            Set<String> chunkGrams = bigrams(chunk.contextualText());
            int overlap = 0;
            for (String gram : queryGrams) {
                if (chunkGrams.contains(gram)) {
                    overlap++;
                }
            }
            if (overlap >= 2) {
                hits.add(new LexicalHit(chunk, overlap));
            }
        }
        hits.sort(Comparator.comparingInt(LexicalHit::overlap).reversed());
        return hits.stream().limit(topK).map(LexicalHit::chunk).toList();
    }

    private static Set<String> bigrams(String raw) {
        String cleaned =
                raw.toLowerCase(Locale.ROOT)
                        .replaceAll("[\\s\\p{Punct}，。？！、；：“”‘’（）【】《》]+", "");
        Set<String> grams = new HashSet<>();
        if (cleaned.length() == 1) {
            grams.add(cleaned);
            return grams;
        }
        for (int i = 0; i < cleaned.length() - 1; i++) {
            grams.add(cleaned.substring(i, i + 2));
        }
        return grams;
    }

    private static ToolExecutionResult buildResult(List<RuleChunk> matched) {
        if (matched.isEmpty()) {
            return notFound();
        }
        String answer =
                matched.stream().map(RuleChunk::content).collect(Collectors.joining("\n"));
        var data = AgentJson.object().put("found", true).put("answer", answer);
        var items = data.putArray("matches");
        var contexts = new ArrayList<RetrievedContext>(matched.size());
        for (RuleChunk chunk : matched) {
            items.addObject()
                    .put("id", chunk.id())
                    .put("topic", chunk.topic())
                    .put("section", chunk.breadcrumb())
                    .put("content", chunk.content());
            contexts.add(new RetrievedContext(chunk.id(), chunk.content()));
        }
        return new ToolExecutionResult(data, List.of(), "已查询平台规则", contexts);
    }

    private static ToolExecutionResult notFound() {
        return new ToolExecutionResult(
                AgentJson.object().put("found", false), List.of(), "未查到对应的平台规则");
    }
}
