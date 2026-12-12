package elm.trade.mapper;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OrderCompletedOutboxRow {
    private String orderNo;
    private long userId;
    private long amountCents;
    private LocalDateTime completedAt;
}
