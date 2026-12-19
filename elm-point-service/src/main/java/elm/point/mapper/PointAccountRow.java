package elm.point.mapper;

import lombok.Data;

@Data
public class PointAccountRow {
    private long id;
    private int balance;
    private String cacheVersion;
}
