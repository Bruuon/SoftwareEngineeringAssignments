package elm.api.dto;

/** 积分抵扣结果。points 为实际使用积分，discountCents 为实际抵扣金额（分）。 */
public record PointDeductionResult(int points, long discountCents) {}
