package elm.point.vo;

import java.time.LocalDateTime;

public record PointTransactionVO(
        String txNo,
        String bizNo,
        String txType,
        String sourceType,
        int points,
        int balanceAfter,
        String remark,
        LocalDateTime createdAt) {}
