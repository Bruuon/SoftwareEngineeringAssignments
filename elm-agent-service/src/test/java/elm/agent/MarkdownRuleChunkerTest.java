package elm.agent;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

class MarkdownRuleChunkerTest {

    @Test
    void preservesSectionHierarchyAndInjectsBreadcrumbIntoContextualText() {
        String markdown =
                """
                # 外卖平台通用规则知识库

                ## 起送与结算规则

                ### 起送价计算 [minimum_order]
                起送价只看商品小计，配送费不计入起送金额。商品总额低于店铺起送价时无法提交订单。

                ### 红包与起送门槛 [coupon_minimum_order]
                先用优惠前的商品小计判断是否达到起送价，再计算红包优惠。
                """;

        var chunks = new MarkdownRuleChunker(220, 1).chunk(markdown);

        assertEquals(2, chunks.size());
        RuleChunk first = chunks.get(0);
        assertEquals("rule:minimum_order", first.id());
        assertEquals("minimum_order", first.topic());
        assertEquals("起送与结算规则 > 起送价计算", first.breadcrumb());
        assertTrue(first.content().contains("配送费不计入起送金额"));
        assertFalse(first.content().contains("先用优惠前的商品小计"));
        assertEquals(
                "【起送与结算规则 > 起送价计算】" + first.content(),
                first.contextualText());

        RuleChunk second = chunks.get(1);
        assertEquals("rule:coupon_minimum_order", second.id());
        assertEquals("coupon_minimum_order", second.topic());
        assertTrue(second.contextualText().startsWith("【起送与结算规则 > 红包与起送门槛】"));
    }

    @Test
    void splitsLongSectionAlongChineseSentenceBoundariesWithSentenceOverlap() {
        String markdown =
                """
                ## 虚拟钱包与透支规则

                ### VIP 透支计息与还款 [wallet_overdraft]
                VIP 默认透支额度 500 元，透支后享有 7 天免息期。超过免息期后按未还本金计息，默认日利率 0.05%。存在未付利息时不能新增透支，还款时先还利息再还本金。
                """;

        var chunks = new MarkdownRuleChunker(62, 1).chunk(markdown);

        assertTrue(chunks.size() >= 2, "超长章节应按句界切分为多个子切片");
        assertEquals("rule:wallet_overdraft#1", chunks.get(0).id());
        assertEquals("rule:wallet_overdraft#2", chunks.get(1).id());
        for (RuleChunk chunk : chunks) {
            assertEquals("wallet_overdraft", chunk.topic());
            assertTrue(chunk.content().endsWith("。"), "切片必须在完整句号处断开，不能截断数字或半句话");
            assertTrue(
                    chunk.contextualText().startsWith("【虚拟钱包与透支规则 > VIP 透支计息与还款】"),
                    "拆分后的每个子切片都应保留章节面包屑上下文");
        }
        assertTrue(
                chunks.get(1).content().contains("默认日利率 0.05%。"),
                "相邻子切片应按句重叠保留前一句上下文，防止指代断裂");
        assertTrue(chunks.get(1).content().contains("先还利息再还本金。"));
    }

    @Test
    void loadsBundledPlatformRulesKnowledgeBaseCoveringAllFifteenCoreTopics() {
        var chunks = new MarkdownRuleChunker().chunkResource("knowledge/platform-rules.md");

        assertFalse(chunks.isEmpty());
        Set<String> topics = chunks.stream().map(RuleChunk::topic).collect(Collectors.toSet());
        assertEquals(
                Set.of(
                        "minimum_order",
                        "coupon_minimum_order",
                        "payable_amount",
                        "coupon_stacking",
                        "free_delivery",
                        "coupon_and_points",
                        "category_coupon",
                        "discount_coupon",
                        "wallet_recharge",
                        "wallet_withdrawal",
                        "wallet_overdraft",
                        "wallet_payment",
                        "order_cancel",
                        "coupon_inflation",
                        "coupon_recall"),
                topics);
        String inflationText =
                chunks.stream()
                        .filter(chunk -> "coupon_inflation".equals(chunk.topic()))
                        .map(RuleChunk::content)
                        .collect(Collectors.joining());
        assertTrue(inflationText.contains("浏览 3 家店加 2 元"));
        assertTrue(inflationText.contains("分享加 3 元"));
        assertTrue(inflationText.contains("连续登录 2 天加 5 元"));

        String rechargeText =
                chunks.stream()
                        .filter(chunk -> "wallet_recharge".equals(chunk.topic()))
                        .map(RuleChunk::content)
                        .collect(Collectors.joining());
        assertTrue(rechargeText.contains("赠金优先用于订单消费"));

        String recallText =
                chunks.stream()
                        .filter(chunk -> "coupon_recall".equals(chunk.topic()))
                        .map(RuleChunk::content)
                        .collect(Collectors.joining());
        assertTrue(recallText.contains("面额更大、有效期更短"));
    }
}
