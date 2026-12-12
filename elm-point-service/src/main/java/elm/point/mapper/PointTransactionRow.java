package elm.point.mapper;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PointTransactionRow {
    private String txNo;
    private String bizNo;
    private String txType;
    private String sourceType;
    private int points;
    private int balanceAfter;
    private String remark;
    private LocalDateTime createdAt;
}
