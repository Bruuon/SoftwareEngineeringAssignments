package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

class PlatformRulesToolTest {
    private final PlatformRulesTool tool = new PlatformRulesTool();

    @ParameterizedTest
    @CsvSource({
        "category_coupon, 只计算指定品类的商品小计",
        "category_coupon, 不超过该品类的商品小计",
        "discount_coupon, 优惠金额向下取整到分",
        "discount_coupon, 不超过封顶金额和商品小计",
        "wallet_recharge, 只取最高档",
        "wallet_recharge, 满 500 元赠 40 元",
        "wallet_withdrawal, 10%",
        "wallet_withdrawal, 最低 0.01 元",
        "wallet_withdrawal, 按提现本金占比",
        "wallet_overdraft, 7 天免息",
        "wallet_overdraft, 日利率 0.05%",
        "wallet_overdraft, 先还利息",
        "wallet_payment, 先扣赠金再扣本金",
        "order_cancel, 待派送",
        "order_cancel, 退回红包",
        "order_cancel, 积分",
        "coupon_inflation, 每张券每项任务只能使用一次",
        "coupon_inflation, 过期",
        "coupon_recall, 启用回归红包模板",
        "coupon_recall, 从未下单",
        "coupon_recall, 每人最多一次",
        "free_delivery, 普通红包不抵扣配送费",
        "minimum_order, 配送费不计入起送金额",
        "coupon_minimum_order, 优惠前的商品小计",
        "payable_amount, 商品小计加配送费",
        "payable_amount, 积分抵扣",
        "coupon_and_points, 先算红包优惠",
        "coupon_and_points, 剩余应付金额",
        "coupon_stacking, 最多使用一张红包",
        "free_delivery, 按商品小计判断",
        "free_delivery, 不超过本单配送费",
        "free_delivery, 面额为 0 时全免"
    })
    void returnsTheSupportedRule(String topic, String expected) {
        var result = tool.execute(AgentJson.object().put("topic", topic));

        assertTrue(result.data().path("found").asBoolean());
        assertTrue(result.data().path("answer").asText().contains(expected));
        assertTrue(result.cards().isEmpty());
        assertTrue(tool.retrieval());
        assertEquals(
                List.of(new RetrievedContext("rule:" + topic, result.data().path("answer").asText())),
                result.contexts());
    }

    @Test
    void leavesUnlistedQuestionsUnanswered() {
        var result = tool.execute(AgentJson.object().put("topic", "refund"));
        var data = result.data();
        assertTrue(result.contexts().isEmpty());

        assertFalse(data.path("found").asBoolean(true));
        assertFalse(data.has("answer"));
    }

    @Test
    void advertisesNaturalLanguageQueryAndSupportedTopicsInSchema() {
        var schema = AgentJson.JSON.valueToTree(tool.parametersSchema());

        assertEquals("string", schema.at("/properties/query/type").asText());
        var topics = new java.util.HashSet<String>();
        schema.at("/properties/topic/enum").forEach(topic -> topics.add(topic.asText()));
        assertEquals(
                Set.of("minimum_order", "coupon_minimum_order", "payable_amount",
                        "coupon_stacking", "free_delivery", "coupon_and_points",
                        "category_coupon", "discount_coupon", "wallet_recharge",
                        "wallet_withdrawal", "wallet_overdraft", "wallet_payment",
                        "order_cancel", "coupon_inflation", "coupon_recall"),
                topics);
        assertFalse(
                schema.path("required").toString().contains("\"topic\""),
                "引入语义向量检索后，允许直接传自然语言 query 而不强制指定枚举 topic");
    }

    @Test
    void retrievesTopMatchingRuleChunksBySemanticVectorQueryAndCachesChunkEmbeddings() {
        List<RuleChunk> sampleChunks =
                List.of(
                        new RuleChunk(
                                "rule:wallet_overdraft",
                                "wallet_overdraft",
                                "虚拟钱包 > VIP 透支",
                                "VIP 默认透支额度 500 元，7 天免息期后日利率 0.05%，先还利息再还本金。",
                                "【虚拟钱包 > VIP 透支】VIP 默认透支额度 500 元，7 天免息期后日利率 0.05%，先还利息再还本金。"),
                        new RuleChunk(
                                "rule:wallet_payment",
                                "wallet_payment",
                                "虚拟钱包 > 付款顺序",
                                "钱包付款先扣赠金再扣本金，不足部分可使用 VIP 剩余额度。",
                                "【虚拟钱包 > 付款顺序】钱包付款先扣赠金再扣本金，不足部分可使用 VIP 剩余额度。"),
                        new RuleChunk(
                                "rule:minimum_order",
                                "minimum_order",
                                "结算 > 起送价",
                                "起送价只看商品小计，配送费不计入起送金额。",
                                "【结算 > 起送价】起送价只看商品小计，配送费不计入起送金额。"));

        List<List<String>> recordedCalls = new ArrayList<>();
        EmbeddingPort stubEmbedding =
                new EmbeddingPort() {
                    @Override
                    public boolean configured() {
                        return true;
                    }

                    @Override
                    public String model() {
                        return "text-embedding-v4";
                    }

                    @Override
                    public int dimensions() {
                        return 3;
                    }

                    @Override
                    public List<float[]> embed(List<String> texts) {
                        recordedCalls.add(List.copyOf(texts));
                        return texts.stream()
                                .map(
                                        text -> {
                                            if (text.contains("透支") || text.contains("免息") || text.contains("借钱")) {
                                                return new float[] {1.0f, 0.1f, 0.0f};
                                            }
                                            if (text.contains("先扣") || text.contains("先花") || text.contains("付款顺序")) {
                                                return new float[] {0.1f, 1.0f, 0.0f};
                                            }
                                            if (text.contains("起送")) {
                                                return new float[] {0.0f, 0.0f, 1.0f};
                                            }
                                            return new float[] {-1.0f, 0.0f, 0.0f};
                                        })
                                .toList();
                    }
                };

        var ragTool = new PlatformRulesTool(stubEmbedding, sampleChunks);
        var first =
                ragTool.execute(
                        AgentJson.object()
                                .put("query", "VIP借钱免息几天，利息怎么算")
                                .put("topK", 1));

        assertTrue(first.data().path("found").asBoolean());
        assertTrue(first.data().path("answer").asText().contains("0.05%"));
        assertEquals(1, first.contexts().size());
        assertEquals("rule:wallet_overdraft", first.contexts().get(0).id());
        assertEquals(2, recordedCalls.size(), "首次检索应只向量化一次知识库切片和一次用户问题");

        var second =
                ragTool.execute(
                        AgentJson.object()
                                .put("query", "买饭用钱包先花自己充的钱还是赠金")
                                .put("topK", 1));
        assertTrue(second.data().path("found").asBoolean());
        assertEquals("rule:wallet_payment", second.contexts().get(0).id());
        assertEquals(3, recordedCalls.size(), "第二次检索应复用已缓存的切片向量，仅向量化新问题");
        assertEquals(1, recordedCalls.get(2).size());
    }

    @Test
    void returnsNotFoundWhenHighestVectorSimilarityFallsBelowThreshold() {
        List<RuleChunk> sampleChunks =
                List.of(
                        new RuleChunk(
                                "rule:minimum_order",
                                "minimum_order",
                                "结算 > 起送价",
                                "起送价只看商品小计，配送费不计入起送金额。",
                                "【结算 > 起送价】起送价只看商品小计，配送费不计入起送金额。"));
        EmbeddingPort orthogonal = mock(EmbeddingPort.class);
        when(orthogonal.configured()).thenReturn(true);
        when(orthogonal.embed(anyList()))
                .thenAnswer(
                        invocation -> {
                            List<String> texts = invocation.getArgument(0);
                            return texts.stream()
                                    .map(
                                            t ->
                                                    t.contains("起送")
                                                            ? new float[] {1.0f, 0.0f}
                                                            : new float[] {0.1f, 0.995f})
                                    .toList();
                        });

        var ragTool = new PlatformRulesTool(orthogonal, sampleChunks);
        var result = ragTool.execute(AgentJson.object().put("query", "外卖一般几分钟能送到"));

        assertFalse(result.data().path("found").asBoolean(true));
        assertTrue(result.contexts().isEmpty());
    }

    @Test
    void fallsBackGracefullyWhenEmbeddingCallFails() {
        EmbeddingPort failing = mock(EmbeddingPort.class);
        when(failing.configured()).thenReturn(true);
        when(failing.embed(anyList())).thenThrow(new BusinessException("暂时无法连接百炼"));

        var ragTool = new PlatformRulesTool(failing);
        var result = ragTool.execute(AgentJson.object().put("query", "VIP 透支免息期和日利率怎么算"));

        assertTrue(result.data().path("found").asBoolean());
        assertTrue(result.data().path("answer").asText().contains("0.05%"));
        assertFalse(result.contexts().isEmpty());
    }

    @Test
    void fusesVectorAndLexicalRecallAndReranksRuleChunksToPruneDistractors() {
        List<RuleChunk> sampleChunks =
                List.of(
                        new RuleChunk(
                                "rule:wallet_overdraft",
                                "wallet_overdraft",
                                "虚拟钱包 > VIP 透支",
                                "VIP 默认透支额度 500 元，7 天免息期后日利率 0.05%，先还利息再还本金。",
                                "【虚拟钱包 > VIP 透支】VIP 默认透支额度 500 元，7 天免息期后日利率 0.05%，先还利息再还本金。"),
                        new RuleChunk(
                                "rule:wallet_withdrawal",
                                "wallet_withdrawal",
                                "虚拟钱包 > 提现手续费",
                                "提现手续费 10%，最低 0.01 元。",
                                "【虚拟钱包 > 提现手续费】提现手续费 10%，最低 0.01 元。"),
                        new RuleChunk(
                                "rule:wallet_recharge",
                                "wallet_recharge",
                                "虚拟钱包 > 充值赠金",
                                "满 500 元赠 40 元，只取最高档。",
                                "【虚拟钱包 > 充值赠金】满 500 元赠 40 元，只取最高档。"));

        EmbeddingPort flatEmbedding =
                new EmbeddingPort() {
                    @Override
                    public boolean configured() {
                        return true;
                    }

                    @Override
                    public String model() {
                        return "text-embedding-v4";
                    }

                    @Override
                    public int dimensions() {
                        return 2;
                    }

                    @Override
                    public List<float[]> embed(List<String> texts) {
                        return texts.stream().map(t -> new float[] {0.8f, 0.6f}).toList();
                    }
                };

        RerankPort stubRerank =
                new RerankPort() {
                    @Override
                    public boolean configured() {
                        return true;
                    }

                    @Override
                    public String model() {
                        return "qwen3-rerank";
                    }

                    @Override
                    public List<RankedDocument> rerank(
                            String query, List<String> documents, int topN) {
                        var list = new ArrayList<RankedDocument>();
                        for (int i = 0; i < documents.size(); i++) {
                            double score = documents.get(i).contains("0.05%") ? 0.91 : 0.25;
                            list.add(new RankedDocument(i, score));
                        }
                        list.sort(
                                java.util.Comparator.comparingDouble(RankedDocument::score)
                                        .reversed());
                        return list.stream().limit(topN).toList();
                    }
                };

        var ragTool = new PlatformRulesTool(flatEmbedding, stubRerank, sampleChunks);
        var result =
                ragTool.execute(AgentJson.object().put("query", "VIP 透支免息期和利息怎么算"));

        assertTrue(result.data().path("found").asBoolean());
        assertEquals(
                List.of("rule:wallet_overdraft"),
                result.contexts().stream().map(RetrievedContext::id).toList(),
                "重排序精排应仅保留高相关的目标规则切片，剔除同目录低相关干扰切片");
    }

    @Test
    void fallsBackToHybridRrfWhenRerankFails() {
        List<RuleChunk> sampleChunks =
                List.of(
                        new RuleChunk(
                                "rule:wallet_overdraft",
                                "wallet_overdraft",
                                "虚拟钱包 > VIP 透支",
                                "VIP 默认透支额度 500 元，7 天免息期后日利率 0.05%。",
                                "【虚拟钱包 > VIP 透支】VIP 默认透支额度 500 元，7 天免息期后日利率 0.05%。"),
                        new RuleChunk(
                                "rule:minimum_order",
                                "minimum_order",
                                "结算 > 起送价",
                                "起送价只看商品小计，配送费不计入起送金额。",
                                "【结算 > 起送价】起送价只看商品小计，配送费不计入起送金额。"));
        EmbeddingPort flatEmbedding =
                new EmbeddingPort() {
                    @Override
                    public boolean configured() {
                        return true;
                    }

                    @Override
                    public String model() {
                        return "text-embedding-v4";
                    }

                    @Override
                    public int dimensions() {
                        return 2;
                    }

                    @Override
                    public List<float[]> embed(List<String> texts) {
                        return texts.stream().map(t -> new float[] {0.8f, 0.6f}).toList();
                    }
                };
        RerankPort failingRerank = mock(RerankPort.class);
        when(failingRerank.configured()).thenReturn(true);
        when(failingRerank.rerank(anyString(), anyList(), anyInt()))
                .thenThrow(new BusinessException("重排序超时"));

        var ragTool = new PlatformRulesTool(flatEmbedding, failingRerank, sampleChunks);
        var result = ragTool.execute(AgentJson.object().put("query", "VIP 透支利息怎么算"));

        assertTrue(result.data().path("found").asBoolean());
        assertEquals("rule:wallet_overdraft", result.contexts().get(0).id());
    }
}
