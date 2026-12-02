package elm.coupon.vo;

import elm.coupon.entity.CouponTemplate;

import java.time.LocalDateTime;

public record CouponTemplateVO(
        Long id,
        String name,
        Integer type,
        Long faceValue,
        Long threshold,
        Integer discountRate,
        Long maxDiscount,
        Long categoryId,
        Long shopId,
        Integer validMode,
        LocalDateTime validFrom,
        LocalDateTime validTo,
        Integer validHours,
        Integer totalStock,
        Integer remainingStock,
        Integer perUserLimit,
        Integer status,
        Boolean inflatable,
        Long inflateMax,
        Long inflateMinStep,
        Long inflateMaxStep,
        Integer inflateTimes,
        Integer inflateValidHours,
        Integer inflateMode,
        String inflateTaskRules,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static CouponTemplateVO from(CouponTemplate template) {
        return new CouponTemplateVO(
                template.getId(),
                template.getName(),
                template.getType(),
                template.getFaceValue(),
                template.getThreshold(),
                template.getDiscountRate(),
                template.getMaxDiscount(),
                template.getCategoryId(),
                template.getShopId(),
                template.getValidMode(),
                template.getValidFrom(),
                template.getValidTo(),
                template.getValidHours(),
                template.getTotalStock(),
                template.getRemainingStock(),
                template.getPerUserLimit(),
                template.getStatus(),
                template.getInflatable(),
                template.getInflateMax(),
                template.getInflateMinStep(),
                template.getInflateMaxStep(),
                template.getInflateTimes(),
                template.getInflateValidHours(),
                template.getInflateMode(),
                template.getInflateTaskRules(),
                template.getCreatedAt(),
                template.getUpdatedAt());
    }
}
