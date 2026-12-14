package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class PlatformRulesTool implements AgentTool {
    private final EmbeddingPort embedding;

    public PlatformRulesTool() {
        this(EmbeddingPort.disabled());
    }

    @Autowired
    public PlatformRulesTool(EmbeddingPort embedding) {
        this.embedding = embedding;
    }

    public PlatformRulesTool(EmbeddingPort embedding, List<RuleChunk> chunks) {
        this.embedding = embedding;
    }
    private static final Map<String, String> ANSWERS =
            Map.ofEntries(
                    Map.entry(
                            "wallet_recharge",
                            "默认单笔充值满 100 元赠 5 元、满 500 元赠 40 元、满 1000 元赠 100 元，只取最高档。具体优惠以当前活动为准。"),
                    Map.entry(
                            "wallet_withdrawal",
                            "仅本金可提现，默认手续费率为 10%，最低 0.01 元，按提现本金占比收回剩余赠金。有未还透支或利息时不能提现。实际费率以当前规则为准。"),
                    Map.entry(
                            "wallet_overdraft",
                            "VIP 默认透支额度 500 元，透支后有 7 天免息期，之后按未还本金计息，默认日利率 0.05%。有未付利息时不能新增透支，还款先还利息再还本金。实际额度和利率以当前配置为准。"),
                    Map.entry(
                            "wallet_payment",
                            "钱包付款先扣赠金再扣本金，不足部分在符合透支条件时可使用 VIP 剩余额度。"),
                    Map.entry(
                            "order_cancel",
                            "顾客只能取消本人待派送的订单，派送后不能取消。取消成功后回补菜品库存，退回红包和已用积分，钱包支付按原支付分摊退回。"),
                    Map.entry(
                            "coupon_inflation",
                            "可膨胀红包分随机和任务两种方式，每张券每项任务只能使用一次。增幅、次数和金额上限以红包配置为准，已使用、失效或过期的红包不能膨胀。"),
                    Map.entry(
                            "coupon_recall",
                            "启用回归红包模板后，从未下单且所有新人红包均未使用、全部过期达到等待期（默认 7 天）的顾客可获回归红包，每人最多一次。实际发放以活动为准。"),
                    Map.entry("minimum_order", "起送价只看商品小计，配送费不计入起送金额。"),
                    Map.entry(
                            "coupon_minimum_order",
                            "先用优惠前的商品小计判断是否达到起送价，再计算红包优惠。"),
                    Map.entry(
                            "payable_amount",
                            "应付金额等于商品小计加配送费，再减去实际生效的红包优惠和积分抵扣金额。"),
                    Map.entry("coupon_stacking", "同一笔订单最多使用一张红包，能否使用以结算校验为准。"),
                    Map.entry(
                            "free_delivery",
                            "普通红包不抵扣配送费。免配送费券的使用门槛按商品小计判断。面额为 0 时全免，否则最多减去券面额，抵扣不超过本单配送费。"),
                    Map.entry(
                            "category_coupon",
                            "品类券门槛只计算指定品类的商品小计，其他品类不能凑单。达到门槛后按面额抵扣，不超过该品类的商品小计。"),
                    Map.entry(
                            "discount_coupon",
                            "商品小计达到门槛后，按商品小计乘以（1 减去折扣率）计算优惠。优惠金额向下取整到分，不超过封顶金额和商品小计。"),
                    Map.entry(
                            "coupon_and_points",
                            "红包和积分可以同用。先算红包优惠，仍需付款时可申请用积分抵扣剩余应付金额，实际抵扣以结算为准。"));

    @Override
    public String name() {
        return "lookup_platform_rules";
    }

    @Override
    public String description() {
        return "查询平台通用规则。wallet_recharge 是充值赠金，wallet_withdrawal 是提现费用及赠金收回，"
                + "wallet_overdraft 是 VIP 透支计息和还款，wallet_payment 是钱包付款扣款顺序，"
                + "order_cancel 是取消条件及款项、红包和积分退回，coupon_inflation 是红包膨胀，"
                + "coupon_recall 是新人红包过期补发，minimum_order 是起送价是否包含配送费，"
                + "coupon_minimum_order 是用红包是否影响起送门槛，"
                + "payable_amount 是应付金额计算方式，coupon_stacking 是红包能否叠加，"
                + "free_delivery 是红包能否抵配送费及免配送费券的门槛和上限，"
                + "category_coupon 是品类券门槛和抵扣范围，discount_coupon 是折扣券计算和封顶方式，"
                + "coupon_and_points 是红包与积分能否同用以及抵扣顺序。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of("topic", Map.of("type", "string", "enum", ANSWERS.keySet())),
                "required", List.of("topic"));
    }

    @Override
    public boolean retrieval() {
        return true;
    }

    @Override
    public ToolExecutionResult execute(JsonNode args) {
        String topic = args.path("topic").asText();
        String answer = ANSWERS.get(topic);
        var data = AgentJson.object().put("found", answer != null);
        if (answer == null) {
            return new ToolExecutionResult(data, List.of(), "未查到对应的平台规则");
        }
        data.put("answer", answer);
        return new ToolExecutionResult(
                data,
                List.of(),
                "已查询平台规则",
                List.of(new RetrievedContext("rule:" + topic, answer)));
    }
}
