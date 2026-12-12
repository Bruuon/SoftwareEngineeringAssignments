package elm.point.mapper;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class OrderEarnRuleRow {
    private String earnType;
    private BigDecimal ratio;
    private Integer fixedPoints;
    private int validDays;
    private BigDecimal minOrderAmount;
}
