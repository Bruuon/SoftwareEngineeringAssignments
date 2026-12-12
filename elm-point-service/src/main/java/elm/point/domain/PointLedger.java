package elm.point.domain;

import elm.common.exception.BusinessException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** 顾客积分批次账本：余额与各批次剩余积分保持一致。 */
public final class PointLedger {

    private final long userId;
    private int balance;
    private final List<PointLot> lots;

    public PointLedger(long userId, int balance, List<PointLot> lots) {
        this.userId = userId;
        this.balance = balance;
        this.lots = new ArrayList<>(lots);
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
        PointLot lot = new PointLot(null, sourceType, sourceNo, points, points, expiresAt);
        lots.add(lot);
        balance += points;
        return lot;
    }

    /** 按有效批次的到期时间升序扣减，并记录每批次的分摊。 */
    public PointSpend spend(String bizNo, int points, LocalDateTime now) {
        List<PointLot> ordered =
                lots.stream()
                        .filter(lot -> lot.remaining() > 0 && lot.expiresAt().isAfter(now))
                        .sorted(Comparator.comparing(PointLot::expiresAt))
                        .toList();
        int available = ordered.stream().mapToInt(PointLot::remaining).sum();
        if (available < points) {
            throw new BusinessException("可用积分不足");
        }

        List<PointAllocation> allocations = new ArrayList<>();
        int left = points;
        for (PointLot lot : ordered) {
            if (left == 0) {
                break;
            }
            int used = lot.consume(left);
            if (used > 0) {
                allocations.add(new PointAllocation(lot.id(), used, lot.expiresAt()));
                left -= used;
                balance -= used;
            }
        }
        return new PointSpend(bizNo, allocations);
    }

    /** 作废所有已过期批次的剩余积分，返回被作废的批次。 */
    public List<PointLot> expire(LocalDateTime now) {
        List<PointLot> voided = new ArrayList<>();
        for (PointLot lot : lots) {
            if (lot.remaining() > 0 && !lot.expiresAt().isAfter(now)) {
                int points = lot.consume(lot.remaining());
                balance -= points;
                voided.add(lot);
            }
        }
        return voided;
    }

    /** 取消订单时按原分摊退回各批次。 */
    public void refund(List<PointAllocation> allocations) {
        for (PointAllocation allocation : allocations) {
            PointLot lot =
                    lots.stream()
                            .filter(candidate -> Objects.equals(candidate.id(), allocation.lotId()))
                            .findFirst()
                            .orElseThrow();
            lot.restore(allocation.points());
            balance += allocation.points();
        }
    }
}
