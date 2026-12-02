package elm.coupon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 一次膨胀的结果，前端拿它做动画：从 before 涨到 after */
@Data
public class InflateResultVO {

    private String code;

    private BigDecimal before;

    private BigDecimal after;

    private BigDecimal delta;

    /** 膨胀后的新有效期（通常被缩短） */
    private LocalDateTime validTo;

    /** 还能再膨几次 */
    private Integer remainingTimes;

    /** 是否已到膨胀上限 */
    private boolean reachedMax;

    /** 任务模式下本次完成的任务；随机模式为 null */
    private String taskType;
}
