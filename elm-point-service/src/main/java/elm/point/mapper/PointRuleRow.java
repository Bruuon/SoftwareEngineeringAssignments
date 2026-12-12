package elm.point.mapper;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class PointRuleRow {
    private long id;
    private String name;
    private String ruleType;
    private String channel;
    private String earnType;
    private BigDecimal ratio;
    private Integer fixedPoints;
    private int validDays;
    private BigDecimal minOrderAmount;
    private Integer pointsPerYuan;
    private BigDecimal maxDeductRatio;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;
    private boolean enabled;
}
