package elm.point.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import elm.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

class PointLedgerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);
    private static final LocalDateTime NEAR_EXPIRY = LocalDateTime.of(2026, 12, 31, 23, 59, 59);
    private static final LocalDateTime FAR_EXPIRY = LocalDateTime.of(2027, 6, 30, 23, 59, 59);

    @Test
    void earnCreatesLotWithPointsAndExpiry() {
        PointLedger ledger = PointLedger.open(900001L);

        PointLot lot = ledger.earn("ORDER", "ORD-1001", 120, NEAR_EXPIRY);

        assertThat(lot.sourceType()).isEqualTo("ORDER");
        assertThat(lot.sourceNo()).isEqualTo("ORD-1001");
        assertThat(lot.points()).isEqualTo(120);
        assertThat(lot.remaining()).isEqualTo(120);
        assertThat(lot.expiresAt()).isEqualTo(NEAR_EXPIRY);
        assertThat(ledger.balance()).isEqualTo(120);
        assertThat(ledger.lots()).containsExactly(lot);
    }

    @Test
    void spendConsumesLotsByExpiryAscendingAndRecordsAllocations() {
        PointLot far = new PointLot(2L, "ACTIVITY", "ACT-1", 100, 100, FAR_EXPIRY);
        PointLot near = new PointLot(1L, "ORDER", "ORD-1", 100, 100, NEAR_EXPIRY);
        // 故意把远期批次放在前面，只有按过期时间排序才能先扣 near。
        PointLedger ledger = new PointLedger(900001L, 200, new ArrayList<>(List.of(far, near)));

        PointSpend spend = ledger.spend("ORDER:2001", 150, NOW);

        assertThat(spend.points()).isEqualTo(150);
        assertThat(spend.allocations()).hasSize(2);
        assertThat(spend.allocations().get(0).lotId()).isEqualTo(1L);
        assertThat(spend.allocations().get(0).points()).isEqualTo(100);
        assertThat(spend.allocations().get(0).expiresAt()).isEqualTo(NEAR_EXPIRY);
        assertThat(spend.allocations().get(1).lotId()).isEqualTo(2L);
        assertThat(spend.allocations().get(1).points()).isEqualTo(50);
        assertThat(spend.allocations().get(1).expiresAt()).isEqualTo(FAR_EXPIRY);
        assertThat(near.remaining()).isZero();
        assertThat(far.remaining()).isEqualTo(50);
        assertThat(ledger.balance()).isEqualTo(50);
    }

    @Test
    void spendSkipsExpiredLotsIncludingThoseExpiringNow() {
        PointLot expired = new PointLot(1L, "ORDER", "ORD-OLD", 40, 40, NOW.minusSeconds(1));
        PointLot due = new PointLot(2L, "ORDER", "ORD-DUE", 40, 40, NOW);
        PointLot valid = new PointLot(3L, "ORDER", "ORD-NEW", 100, 100, NEAR_EXPIRY);
        PointLedger ledger = new PointLedger(900001L, 180, List.of(expired, due, valid));

        PointSpend spend = ledger.spend("ORDER:2001", 60, NOW);

        assertThat(spend.allocations()).containsExactly(new PointAllocation(3L, 60, NEAR_EXPIRY));
        assertThat(expired.remaining()).isEqualTo(40);
        assertThat(due.remaining()).isEqualTo(40);
        assertThat(valid.remaining()).isEqualTo(40);
        assertThat(ledger.balance()).isEqualTo(120);
    }

    @Test
    void spendRejectsInsufficientUsablePointsWithoutChangingLedger() {
        PointLot expired = new PointLot(1L, "ORDER", "ORD-OLD", 80, 80, NOW.minusSeconds(1));
        PointLot valid = new PointLot(2L, "ORDER", "ORD-NEW", 20, 20, NEAR_EXPIRY);
        PointLedger ledger = new PointLedger(900001L, 100, List.of(expired, valid));

        Throwable thrown = catchThrowable(() -> ledger.spend("ORDER:2001", 50, NOW));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(BusinessException.class);
            softly.assertThat(ledger.balance()).isEqualTo(100);
            softly.assertThat(expired.remaining()).isEqualTo(80);
            softly.assertThat(valid.remaining()).isEqualTo(20);
        });
    }

    @Test
    void expireVoidsOnlyLotsPastExpiryAndKeepsBalanceConsistent() {
        PointLot expired =
                new PointLot(
                        1L, "ORDER", "ORD-OLD", 80, 80, LocalDateTime.of(2026, 12, 1, 0, 0));
        PointLot valid = new PointLot(2L, "ORDER", "ORD-NEW", 120, 120, FAR_EXPIRY);
        PointLedger ledger = new PointLedger(900001L, 200, new ArrayList<>(List.of(expired, valid)));

        List<PointLot> voided = ledger.expire(NOW);

        assertThat(voided).containsExactly(expired);
        assertThat(expired.remaining()).isZero();
        assertThat(valid.remaining()).isEqualTo(120);
        assertThat(ledger.balance()).isEqualTo(120);
    }

    @Test
    void refundRestoresEachLotWithOriginalExpiry() {
        PointLot near = new PointLot(1L, "ORDER", "ORD-1", 100, 0, NEAR_EXPIRY);
        PointLot far = new PointLot(2L, "ACTIVITY", "ACT-1", 100, 50, FAR_EXPIRY);
        PointLedger ledger = new PointLedger(900001L, 50, new ArrayList<>(List.of(near, far)));

        ledger.refund(
                List.of(
                        new PointAllocation(1L, 100, NEAR_EXPIRY),
                        new PointAllocation(2L, 50, FAR_EXPIRY)));

        assertThat(near.remaining()).isEqualTo(100);
        assertThat(near.expiresAt()).isEqualTo(NEAR_EXPIRY);
        assertThat(far.remaining()).isEqualTo(100);
        assertThat(far.expiresAt()).isEqualTo(FAR_EXPIRY);
        assertThat(ledger.balance()).isEqualTo(200);
    }
}
