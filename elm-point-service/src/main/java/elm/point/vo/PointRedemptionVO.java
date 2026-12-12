package elm.point.vo;

import java.time.LocalDateTime;

public record PointRedemptionVO(
        String redemptionNo, long goodsId, String goodsName, int points,
        String pickupLocation, LocalDateTime createdAt) {}
