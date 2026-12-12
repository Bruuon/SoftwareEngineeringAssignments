package elm.point.domain;

import java.time.LocalDateTime;

/** 积分批次：一次入账形成一批，按各自的过期时间失效。 */
public final class PointLot {

    private final Long id;
    private final String sourceType;
    private final String sourceNo;
    private final int points;
    private int remaining;
    private final LocalDateTime expiresAt;

    public PointLot(
            Long id, String sourceType, String sourceNo, int points, LocalDateTime expiresAt) {
        this(id, sourceType, sourceNo, points, points, expiresAt);
    }

    public PointLot(
            Long id,
            String sourceType,
            String sourceNo,
            int points,
            int remaining,
            LocalDateTime expiresAt) {
        this.id = id;
        this.sourceType = sourceType;
        this.sourceNo = sourceNo;
        this.points = points;
        this.remaining = remaining;
        this.expiresAt = expiresAt;
    }

    public Long id() {
        return id;
    }

    public String sourceType() {
        return sourceType;
    }

    public String sourceNo() {
        return sourceNo;
    }

    public int points() {
        return points;
    }

    public int remaining() {
        return remaining;
    }

    public LocalDateTime expiresAt() {
        return expiresAt;
    }

    /** 从本批次扣减积分，返回实际扣减数量。 */
    public int consume(int points) {
        int used = Math.min(points, remaining);
        remaining -= used;
        return used;
    }

    /** 退回积分，有效期保持原批次的 expiresAt。 */
    public void restore(int points) {
        remaining += points;
    }
}
