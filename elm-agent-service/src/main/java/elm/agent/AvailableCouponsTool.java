package elm.agent;

import static elm.agent.AgentJson.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;

import elm.api.client.*;

import org.springframework.stereotype.Component;

import java.math.*;
import java.util.*;

@Component
public class AvailableCouponsTool implements AgentTool {
    private final AgentCouponsClient coupons;

    public AvailableCouponsTool(AgentCouponsClient coupons) {
        this.coupons = coupons;
    }

    public String name() {
        return "list_available_coupons";
    }

    public String description() {
        return "查询当前顾客可用的红包和可以领取的红包";
    }

    public Map<String, Object> parametersSchema() {
        return Map.of("type", "object", "properties", Map.of("shopId", Map.of("type", "integer")));
    }

    public ToolExecutionResult execute(JsonNode args) {
        var snapshot = coupons.snapshot(shopId(args));
        var data = object();
        var owned = data.putArray("owned");
        var available = data.putArray("claimable");
        var cards = new ArrayList<JsonNode>();
        for (var entry : snapshot.path("owned")) {
            if (!entry.path("used").asBoolean()) {
                owned.add(entry);
            }
        }
        for (var entry : snapshot.path("claimable")) {
            if (!entry.path("claimed").asBoolean()) {
                available.add(entry);
                cards.add(((ObjectNode) entry.deepCopy()).put("type", "COUPON_CLAIM_CARD"));
            }
        }
        return new ToolExecutionResult(data, cards, "已核对可用红包和可领优惠");
    }
}
