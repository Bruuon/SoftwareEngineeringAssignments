package elm.coupon.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AgentCouponsSnapshot {
    private final CouponQueryService coupons;
    private final CouponTemplateService templates;

    private final Clock clock;
    private static final List<String> KINDS =
            List.of("", "NO_THRESHOLD", "FULL_REDUCTION", "DISCOUNT", "CATEGORY", "FREE_DELIVERY");

    public JsonNode read(Long shopId) {
        var result = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        var owned = result.putArray("owned");
        for (var coupon : coupons.listMine("unused")) {
            if (shopId != null
                    && coupon.getShopId() != null
                    && !Objects.equals(shopId, coupon.getShopId())) {
                continue;
            }
            if (coupon.getValidFrom() != null
                    && coupon.getValidFrom().isAfter(LocalDateTime.now(clock))) {
                continue;
            }
            var entry =
                    owned.addObject()
                            .put("code", coupon.getCode())
                            .put("name", coupon.getTemplateName())
                            .put("amount", coupon.getFaceValue())
                            .put("threshold", coupon.getThreshold())
                            .put("maxDiscount", coupon.getMaxDiscount())
                            .put("inflatable", coupon.getInflatable());
            describe(
                    entry,
                    coupon.getType(),
                    coupon.getShopId(),
                    coupon.getCategoryId(),
                    coupon.getDiscountRate());
        }
        var claimable = result.putArray("claimable");
        var now = LocalDateTime.now(clock);
        for (var template : templates.listClaimable(shopId)) {
            if ((template.getValidFrom() != null && template.getValidFrom().isAfter(now))
                    || (template.getValidTo() != null && template.getValidTo().isBefore(now))) {
                continue;
            }
            if (!Boolean.TRUE.equals(template.getClaimable()) || template.getClaimedCount() > 0) {
                continue;
            }
            var entry =
                    claimable
                            .addObject()
                            .put("templateId", template.getId())
                            .put("name", template.getName())
                            .put("amount", yuan(template.getFaceValue()))
                            .put("threshold", yuan(template.getThreshold()));
            if (template.getMaxDiscount() != null) {
                entry.put("maxDiscount", yuan(template.getMaxDiscount()));
            }
            describe(
                    entry,
                    template.getType(),
                    template.getShopId(),
                    template.getCategoryId(),
                    template.getDiscountRate());
        }
        return result;
    }

    private static BigDecimal yuan(Long cents) {
        return BigDecimal.valueOf(cents == null ? 0 : cents, 2);
    }

    private static void describe(
            ObjectNode entry, int type, Long shop, Long category, Integer rate) {
        entry.put("kind", KINDS.get(type)).put("shopId", shop).put("categoryId", category);
        if (rate != null) {
            entry.put("rate", BigDecimal.valueOf(rate, 2));
        }
    }
}
