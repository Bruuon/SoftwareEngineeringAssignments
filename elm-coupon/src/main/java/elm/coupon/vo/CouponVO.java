package elm.coupon.vo;

import elm.coupon.constant.CouponStatus;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.support.Money;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 对外的一张券。只暴露用户该看的：券码、规则、面额、有效期、状态。
 * 自增 id、userId、requestId、version 这些内部字段一律不出。金额为元。
 */
@Data
public class CouponVO {

    private String code;

    private Long templateId;

    private String templateName;

    private Integer type;

    private BigDecimal faceValue;

    private BigDecimal threshold;

    private Integer discountRate;

    private BigDecimal maxDiscount;

    private Long shopId;

    private Long categoryId;

    /** 展示状态：1 待使用、3 已使用、4 已失效。待使用但已过期按已失效展示 */
    private Integer status;

    private LocalDateTime validFrom;

    private LocalDateTime validTo;

    private Boolean inflatable;

    private Integer inflateCount;

    private Integer inflateTimes;

    private BigDecimal inflateMax;

    /** 见 InflateMode */
    private Integer inflateMode;

    /** 任务模式下可做的任务与增幅（元），供前端画任务列表 */
    private java.util.Map<String, BigDecimal> inflateTaskRules;

    /**
     * @param now 用来判定"待使用但已过期"——库里状态不一定及时更新（惰性过期）
     */
    public static CouponVO from(Coupon coupon, CouponTemplate template, LocalDateTime now) {
        CouponVO vo = new CouponVO();
        vo.setCode(coupon.getCode());
        vo.setTemplateId(coupon.getTemplateId());
        vo.setTemplateName(template.getName());
        vo.setType(template.getType());
        vo.setFaceValue(Money.toYuan(coupon.getFaceValue()));
        vo.setThreshold(Money.toYuan(template.getThreshold() == null ? 0L : template.getThreshold()));
        vo.setDiscountRate(template.getDiscountRate());
        vo.setMaxDiscount(template.getMaxDiscount() == null ? null : Money.toYuan(template.getMaxDiscount()));
        vo.setShopId(template.getShopId());
        vo.setCategoryId(template.getCategoryId());
        vo.setStatus(displayStatus(coupon, now));
        vo.setValidFrom(coupon.getValidFrom());
        vo.setValidTo(coupon.getValidTo());
        vo.setInflatable(Boolean.TRUE.equals(template.getInflatable()));
        vo.setInflateCount(coupon.getInflateCount());
        vo.setInflateTimes(template.getInflateTimes());
        vo.setInflateMax(template.getInflateMax() == null ? null : Money.toYuan(template.getInflateMax()));
        vo.setInflateMode(template.getInflateMode());
        if (template.getInflateTaskRules() != null) {
            java.util.Map<String, BigDecimal> rules = new java.util.LinkedHashMap<>();
            elm.coupon.support.TaskRules.parse(template.getInflateTaskRules())
                    .forEach((task, cents) -> rules.put(task, Money.toYuan(cents)));
            vo.setInflateTaskRules(rules);
        }
        return vo;
    }

    /** 待使用 + 已过有效期 = 已失效；其余照库里的状态 */
    public static int displayStatus(Coupon coupon, LocalDateTime now) {
        if (coupon.getStatus() == CouponStatus.UNUSED && now.isAfter(coupon.getValidTo())) {
            return CouponStatus.EXPIRED;
        }
        return coupon.getStatus();
    }
}
