package elm.point.mapper;

import lombok.Data;

@Data
public class PointSpendRow {
    private long id;
    private long userId;
    private int points;
    private long discountCents;
}
