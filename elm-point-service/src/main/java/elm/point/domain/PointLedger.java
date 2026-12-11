package elm.point.domain;

import java.time.LocalDateTime;
import java.util.List;

/** 顾客积分批次账本：余额与各批次剩余积分保持一致。 */
public final class PointLedger {

    private final long userId;
    private int balance;
    private final List<PointLot> lots;

    public PointLedger(long userId, int balance, List<PointLot> lots) {
        this.userId = userId;
        this.balance = balance;
        this.lots = lots;
    }

    public static PointLedger open(long userId) {
        return new PointLedger(userId, 0, List.of());
    }

    public long userId() {
        return userId;
    }

    public int balance() {
        return balance;
    }

    public List<PointLot> lots() {
        return lots;
    }

    /** 按规则入账，生成新批次。 */
    public PointLot earn(String sourceType, String sourceNo, int points, LocalDateTime expiresAt) {
        return new PointLot(null, sourceType, sourceNo, 0, 0, null);
    }

    /** 按 expiresAt 升序扣减，并记录每批次的分摊。 */
    public PointSpend spend(String bizNo, int points, LocalDateTime now) {
        return new PointSpend(bizNo, List.of());
    }

    /** 作废所有已过期批次的剩余积分，返回被作废的批次。 */
    public List<PointLot> expire(LocalDateTime now) {
        return List.of();
    }

    /** 取消订单时按原分摊退回各批次。 */
    public void refund(List<PointAllocation> allocations) {}
}
