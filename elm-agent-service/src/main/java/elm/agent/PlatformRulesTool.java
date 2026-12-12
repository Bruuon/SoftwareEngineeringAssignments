package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class PlatformRulesTool implements AgentTool {
    private static final Map<String, String> ANSWERS =
            Map.of(
                    "minimum_order", "起送价只看商品小计，配送费不计入起送金额。",
                    "coupon_minimum_order", "先用优惠前的商品小计判断是否达到起送价，再计算红包优惠。",
                    "payable_amount", "应付金额等于商品小计加配送费，再减去实际生效的红包优惠和积分抵扣金额。",
                    "coupon_stacking", "同一笔订单最多使用一张红包，能否使用以结算校验为准。",
                    "free_delivery",
                    "免配送费券的使用门槛按商品小计判断。面额为 0 时全免，否则最多减去券面额，抵扣不超过本单配送费。",
                    "category_coupon",
                    "品类券门槛只计算指定品类的商品小计，其他品类不能凑单。达到门槛后按面额抵扣，不超过该品类的商品小计。",
                    "discount_coupon",
                    "商品小计达到门槛后，按商品小计乘以（1 减去折扣率）计算优惠。优惠金额向下取整到分，不超过封顶金额和商品小计。",
                    "coupon_and_points",
                    "红包和积分可以同用。先算红包优惠，仍需付款时可申请用积分抵扣剩余应付金额，实际抵扣以结算为准。");

    @Override
    public String name() {
        return "lookup_platform_rules";
    }

    @Override
    public String description() {
        return "查询平台通用结算规则。minimum_order 是起送价是否包含配送费，"
                + "coupon_minimum_order 是用红包是否影响起送门槛，"
                + "payable_amount 是应付金额计算方式，coupon_stacking 是红包能否叠加，"
                + "free_delivery 是免配送费券的使用门槛和抵扣上限，"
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
            return new ToolExecutionResult(data, List.of(), "未查到对应的平台结算规则");
        }
        data.put("answer", answer);
        return new ToolExecutionResult(
                data,
                List.of(),
                "已查询平台结算规则",
                List.of(new RetrievedContext("rule:" + topic, answer)));
    }
}
