package elm.point.mapper;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PointDeductionRuleRow {
    private Integer pointsPerYuan;
    private BigDecimal maxDeductRatio;
    private BigDecimal minOrderAmount;
}
