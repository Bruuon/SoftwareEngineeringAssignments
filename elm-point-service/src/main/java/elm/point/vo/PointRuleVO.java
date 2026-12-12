package elm.point.vo;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PointRuleVO(
        long id, String name, String ruleType, String channel, String earnType,
        BigDecimal ratio, Integer fixedPoints, int validDays, BigDecimal minOrderAmount,
        Integer pointsPerYuan, BigDecimal maxDeductRatio, LocalDate effectiveFrom,
        LocalDate effectiveTo, boolean enabled) {}
