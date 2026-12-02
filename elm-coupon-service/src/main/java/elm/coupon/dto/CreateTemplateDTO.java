package elm.coupon.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 创建模板入参。对外金额用元（BigDecimal），进入模块后转成分。
 */
@Data
public class CreateTemplateDTO {

    private String name;

    private Integer type;

    private BigDecimal faceValue;

    private BigDecimal threshold;

    private Integer discountRate;

    private BigDecimal maxDiscount;

    private Long categoryId;

    private Long shopId;

    private Integer validMode;

    private LocalDateTime validFrom;

    private LocalDateTime validTo;

    private Integer validHours;

    private Integer totalStock;

    private Integer perUserLimit;

    private Boolean inflatable;

    private BigDecimal inflateMax;

    private BigDecimal inflateMinStep;

    private BigDecimal inflateMaxStep;

    private Integer inflateTimes;

    private Integer inflateValidHours;

    /** 见 InflateMode，缺省随机 */
    private Integer inflateMode;

    /** 任务模式：任务类型 → 增幅（元） */
    private java.util.Map<String, BigDecimal> inflateTaskRules;
}
