package elm.coupon.vo;

import elm.coupon.entity.CouponTemplate;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 顾客侧领券中心展示对象。
 * 模板金额字段仍保持分，兼容现有前端展示；领取状态由当前登录用户计算。
 */
@Data
public class ClaimableCouponTemplateVO {

    private Long id;

    private String name;

    private Integer type;

    private Long faceValue;

    private Long threshold;

    private Integer discountRate;

    private Long maxDiscount;

    private Long categoryId;

    private Long shopId;

    private Integer validMode;

    private LocalDateTime validFrom;

    private LocalDateTime validTo;

    private Integer validHours;

    private Integer totalStock;

    private Integer remainingStock;

    private Integer perUserLimit;

    private Integer status;

    private Boolean inflatable;

    private Long inflateMax;

    private Long inflateMinStep;

    private Long inflateMaxStep;

    private Integer inflateTimes;

    private Integer inflateValidHours;

    private Integer inflateMode;

    private String inflateTaskRules;

    private Integer claimedCount;

    private Integer claimLimit;

    private Boolean claimable;

    private String unavailableReason;

    public static ClaimableCouponTemplateVO from(CouponTemplate template, int claimedCount) {
        ClaimableCouponTemplateVO vo = new ClaimableCouponTemplateVO();
        vo.setId(template.getId());
        vo.setName(template.getName());
        vo.setType(template.getType());
        vo.setFaceValue(template.getFaceValue());
        vo.setThreshold(template.getThreshold());
        vo.setDiscountRate(template.getDiscountRate());
        vo.setMaxDiscount(template.getMaxDiscount());
        vo.setCategoryId(template.getCategoryId());
        vo.setShopId(template.getShopId());
        vo.setValidMode(template.getValidMode());
        vo.setValidFrom(template.getValidFrom());
        vo.setValidTo(template.getValidTo());
        vo.setValidHours(template.getValidHours());
        vo.setTotalStock(template.getTotalStock());
        vo.setRemainingStock(template.getRemainingStock());
        vo.setPerUserLimit(template.getPerUserLimit());
        vo.setStatus(template.getStatus());
        vo.setInflatable(template.getInflatable());
        vo.setInflateMax(template.getInflateMax());
        vo.setInflateMinStep(template.getInflateMinStep());
        vo.setInflateMaxStep(template.getInflateMaxStep());
        vo.setInflateTimes(template.getInflateTimes());
        vo.setInflateValidHours(template.getInflateValidHours());
        vo.setInflateMode(template.getInflateMode());
        vo.setInflateTaskRules(template.getInflateTaskRules());
        vo.setClaimedCount(claimedCount);
        vo.setClaimLimit(template.getPerUserLimit());
        boolean underLimit = claimedCount < safeLimit(template.getPerUserLimit());
        boolean hasStock = safeStock(template.getRemainingStock()) > 0;
        vo.setClaimable(underLimit && hasStock);
        if (!underLimit) {
            vo.setUnavailableReason("已达领取上限");
        } else if (!hasStock) {
            vo.setUnavailableReason("已抢光");
        } else {
            vo.setUnavailableReason(null);
        }
        return vo;
    }

    private static int safeLimit(Integer limit) {
        return limit == null ? 0 : limit;
    }

    private static int safeStock(Integer stock) {
        return stock == null ? 0 : stock;
    }
}
