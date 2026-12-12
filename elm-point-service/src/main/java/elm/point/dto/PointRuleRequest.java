package elm.point.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PointRuleRequest(
        String name, String ruleType, String channel, String earnType,
        BigDecimal ratio, Integer fixedPoints, Integer validDays, BigDecimal minOrderAmount,
        Integer pointsPerYuan, BigDecimal maxDeductRatio, LocalDate effectiveFrom,
        LocalDate effectiveTo, Boolean enabled) {}
