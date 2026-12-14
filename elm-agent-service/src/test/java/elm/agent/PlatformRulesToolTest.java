package elm.agent;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
    void advertisesOnlySupportedTopics() {
        var schema = AgentJson.JSON.valueToTree(tool.parametersSchema());

        var topics = new java.util.HashSet<String>();
        schema.at("/properties/topic/enum").forEach(topic -> topics.add(topic.asText()));
        assertEquals(
                Set.of("minimum_order", "coupon_minimum_order", "payable_amount",
                        "coupon_stacking", "free_delivery", "coupon_and_points",
                        "category_coupon", "discount_coupon", "wallet_recharge",
                        "wallet_withdrawal", "wallet_overdraft", "wallet_payment",
                        "order_cancel", "coupon_inflation", "coupon_recall"),
                topics);
        assertEquals("topic", schema.at("/required/0").asText());
    }
}
