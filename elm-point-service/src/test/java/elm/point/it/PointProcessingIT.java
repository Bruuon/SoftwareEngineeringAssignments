package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;

import elm.common.event.OrderCompletedEvent;
import elm.point.job.PointExpiryJob;
import elm.point.mq.OrderPointsListener;
import elm.point.service.PointLedgerService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point_processing;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false",
    "spring.autoconfigure.exclude=org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration",
    "elm.points.expiry.cron=-"
})
@Sql("/point-test-schema.sql")
class PointProcessingIT {

    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 10, 12, 0);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 12, 0);

    @Autowired private OrderPointsListener listener;
    @Autowired private PointLedgerService ledger;
    @Autowired private PointExpiryJob expiry;
    @Autowired private JdbcTemplate jdbc;

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Test
    void calculatesPointsUsingRuleEffectiveWhenOrderCompletedAndDeduplicatesDelivery() {
        rule(1, "RATIO", "1.5", null, 30, "2026-12-01", "2026-12-10", true);
        rule(2, "FIXED", null, 100, 10, "2026-12-11", null, true);
        rule(3, "FIXED", null, 300, 10, "2026-12-10", null, false);

        OrderCompletedEvent event = new OrderCompletedEvent("ORD-1", 1L, 1050L, COMPLETED_AT.toString());
        listener.onMessage(event);
        listener.onMessage(event);

        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class))
                .containsExactly(15);
        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots", Integer.class))
                .containsExactly(15);
        assertThat(jdbc.queryForList("SELECT expires_at FROM point_lots", LocalDateTime.class))
                .containsExactly(COMPLETED_AT.plusDays(30));
        assertThat(jdbc.queryForList("SELECT biz_no FROM point_transactions", String.class))
                .containsExactly("ORDER:ORD-1");
    }

    @Test
    void fixedRuleHonorsMinimumOrderAmount() {
        rule(1, "FIXED", null, 25, 7, null, null, true);
        jdbc.update("UPDATE point_rules SET min_order_amount = 15.00 WHERE id = 1");

        listener.onMessage(new OrderCompletedEvent("TOO-SMALL", 1L, 1499L, COMPLETED_AT.toString()));
        listener.onMessage(new OrderCompletedEvent("QUALIFIED", 1L, 1500L, COMPLETED_AT.toString()));

        assertThat(jdbc.queryForList("SELECT source_no FROM point_lots", String.class))
                .containsExactly("QUALIFIED");
        assertThat(jdbc.queryForList("SELECT points FROM point_transactions", Integer.class))
                .containsExactly(25);
    }

    @Test
    void expiresOnlyDueRemaindersOnceAndRecordsTheRunningBalance() {
        ledger.earn(1L, "ORDER", "PARTLY-SPENT", 60, NOW.minusDays(1));
        ledger.earn(1L, "ORDER", "DUE-NOW", 20, NOW);
        ledger.earn(1L, "ORDER", "FUTURE", 10, NOW.plusDays(1));
        jdbc.update("UPDATE point_lots SET remaining = 35 WHERE source_no = 'PARTLY-SPENT'");
        jdbc.update("UPDATE point_accounts SET balance = balance - 25 WHERE user_id = 1");

        expiry.expireDuePoints();
        expiry.expireDuePoints();

        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots ORDER BY id", Integer.class))
                .containsExactly(0, 0, 10);
        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class))
                .containsExactly(10);
        assertThat(jdbc.queryForList("""
                SELECT points FROM point_transactions WHERE tx_type = 'EXPIRE' ORDER BY id
                """, Integer.class)).containsExactly(35, 20);
        assertThat(jdbc.queryForList("""
                SELECT balance_after FROM point_transactions WHERE tx_type = 'EXPIRE' ORDER BY id
                """, Integer.class)).containsExactly(30, 10);
    }

    @Test
    void leavesTheLotAndBalanceUnchangedWhenTheExpiryJournalCannotBeWritten() {
        ledger.earn(1L, "ORDER", "DUE", 20, NOW);
        jdbc.execute("ALTER TABLE point_transactions ADD CONSTRAINT reject_expire CHECK (tx_type <> 'EXPIRE')");

        expiry.expireDuePoints();

        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots", Integer.class))
                .containsExactly(20);
        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class))
                .containsExactly(20);

        jdbc.execute("ALTER TABLE point_transactions DROP CONSTRAINT reject_expire");
        expiry.expireDuePoints();
        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class))
                .containsExactly(0);
    }

    private void rule(long id, String type, String ratio, Integer fixed, int days,
            String start, String end, boolean enabled) {
        jdbc.update("""
                INSERT INTO point_rules
                    (id, rule_type, channel, earn_type, ratio, fixed_points, valid_days,
                     effective_from, effective_to, enabled)
                VALUES (?, 'EARN', 'ORDER', ?, ?, ?, ?, ?, ?, ?)
                """, id, type, ratio, fixed, days, start, end, enabled);
    }
}
