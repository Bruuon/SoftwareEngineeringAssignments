package elm.trade.service;

import com.fasterxml.jackson.databind.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AgentCartSnapshot {
    private final CartService cart;
    private final ObjectMapper json;

    public JsonNode read(Long shopId) {
        var result = json.createArrayNode();
        for (var group : cart.listGrouped()) {
            if (shopId == null || Objects.equals(shopId, group.getShopId())) {
                var entry =
                        result.addObject()
                                .put("shopId", group.getShopId())
                                .put("shopName", group.getShopName())
                                .put("totalAmount", group.getTotalAmount())
                                .put("deliveryFee", group.getDeliveryFee())
                                .put(
                                        "shortAmount",
                                        group.getMinOrderAmount()
                                                .subtract(group.getTotalAmount())
                                                .max(BigDecimal.ZERO));
                entry.set("items", json.valueToTree(group.getItems()));
            }
        }
        return result;
    }
}
