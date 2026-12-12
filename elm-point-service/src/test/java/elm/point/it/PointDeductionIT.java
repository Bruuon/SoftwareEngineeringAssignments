package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.point.service.PointLedgerService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point_deduction;MODE=MySQL;DB_CLOSE_DELAY=-1",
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
@AutoConfigureMockMvc
@Sql("/point-test-schema.sql")
class PointDeductionIT {

    private static final Instant START = Instant.parse("2026-12-12T12:00:00Z");
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(START, ZoneOffset.UTC);
    private static final String PATH = "/internal/points/deductions";
    private static Instant currentTime;

    @Autowired private PointLedgerService ledger;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;

    @TestConfiguration
    static class TestTime {
        @Bean
        @Primary
        Clock deductionClock() {
            return new Clock() {
                @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
                @Override public Clock withZone(java.time.ZoneId zone) { return Clock.fixed(instant(), zone); }
                @Override public Instant instant() { return currentTime; }
            };
        }
    }

    @BeforeEach
    void seedRule() {
        currentTime = START;
        jdbc.update("""
                INSERT INTO point_rules (id, rule_type, channel, valid_days, points_per_yuan,
                                         max_deduct_ratio, enabled)
                VALUES (1, 'DEDUCT', 'ORDER', 365, 100, 0.50, TRUE)
                """);
    }

    @Test
    void spendsOnlyValidLotsByExpiryAndReplaysTheStoredDiscountAfterRuleChanges() throws Exception {
        ledger.earn(1L, "ORDER", "FAR", 90, NOW.plusDays(3));
        ledger.earn(1L, "ORDER", "EXPIRED", 100, NOW);
        ledger.earn(1L, "ORDER", "NEAR", 30, NOW.plusDays(1));

        deduct("CHECKOUT", 1, 100, Integer.MAX_VALUE)
                .andExpect(status().isOk()).andExpect(jsonPath("$.points").value(50))
                .andExpect(jsonPath("$.discountCents").value(50));
        jdbc.update("UPDATE point_rules SET points_per_yuan = 200, enabled = FALSE");
        deduct("CHECKOUT", 1, 100, Integer.MAX_VALUE)
                .andExpect(status().isOk()).andExpect(jsonPath("$.points").value(50))
                .andExpect(jsonPath("$.discountCents").value(50));
        deduct("CHECKOUT", 2, 100, Integer.MAX_VALUE).andExpect(status().isConflict());

        assertThat(jdbc.queryForList("""
                SELECT source_no FROM point_lots JOIN point_spend_allocations a ON lot_id = point_lots.id
                ORDER BY a.id
                """, String.class)).containsExactly("NEAR", "FAR");
        assertThat(jdbc.queryForList("SELECT points FROM point_spend_allocations ORDER BY id", Integer.class))
                .containsExactly(30, 20);
        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots ORDER BY id", Integer.class))
                .containsExactly(70, 100, 0);
        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class)).containsExactly(170);
    }

    @Test
    void roundsDownToWholeCentsWithoutSpendingUnusedPoints() throws Exception {
        jdbc.update("UPDATE point_rules SET points_per_yuan = 300");
        ledger.earn(1L, "ORDER", "SMALL", 10, NOW.plusDays(1));
        deduct("ROUND", 1, 100, 4)
                .andExpect(status().isOk()).andExpect(jsonPath("$.points").value(3))
                .andExpect(jsonPath("$.discountCents").value(1));
        deduct("NO-ACCOUNT", 2, 100, Integer.MAX_VALUE)
                .andExpect(status().isOk()).andExpect(jsonPath("$.points").value(0))
                .andExpect(jsonPath("$.discountCents").value(0));

        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots", Integer.class)).containsExactly(7);
        assertThat(jdbc.queryForList("SELECT points FROM point_transactions WHERE tx_type = 'SPEND'", Integer.class))
                .containsExactly(3);
    }

    @Test
    void refundsEachOriginalLotOnceAndSkipsAllocationsThatAlreadyExpired() throws Exception {
        ledger.earn(1L, "ORDER", "NEAR", 30, NOW.plusDays(1));
        ledger.earn(1L, "ORDER", "FAR", 90, NOW.plusDays(3));
        deduct("CANCEL", 1, 100, Integer.MAX_VALUE).andExpect(status().isOk());

        currentTime = START.plusSeconds(86400);
        refund("CANCEL").andExpect(status().isOk());
        refund("CANCEL").andExpect(status().isOk());

        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots ORDER BY id", Integer.class))
                .containsExactly(0, 90);
        assertThat(jdbc.queryForList("SELECT expires_at FROM point_lots ORDER BY id", LocalDateTime.class))
                .containsExactly(NOW.plusDays(1), NOW.plusDays(3));
        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class)).containsExactly(90);
        assertThat(jdbc.queryForList("SELECT points FROM point_transactions WHERE tx_type = 'REFUND'", Integer.class))
                .containsExactly(20);
    }

    @Test
    void rollsBackLotsAccountAndSpendJournalWhenAllocationCannotBeWritten() throws Exception {
        ledger.earn(1L, "ORDER", "VALID", 90, NOW.plusDays(1));
        jdbc.execute("ALTER TABLE point_spend_allocations ADD CONSTRAINT reject_allocation CHECK (points < 1)");

        deduct("BROKEN", 1, 100, 50).andExpect(status().isConflict());

        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class)).containsExactly(90);
        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots", Integer.class)).containsExactly(90);
        assertThat(jdbc.queryForList("SELECT points FROM point_transactions WHERE tx_type = 'SPEND'", Integer.class))
                .isEmpty();
        assertThat(jdbc.queryForList("SELECT points FROM point_spend_allocations", Integer.class)).isEmpty();
    }

    private ResultActions deduct(String order, long user, long cents, int requested) throws Exception {
        return mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"orderNo":"%s","userId":%d,"payableCents":%d,"requestedPoints":%d}
                """.formatted(order, user, cents, requested)));
    }

    private ResultActions refund(String order) throws Exception {
        return mvc.perform(post(PATH + "/refund").contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderNo\":\"" + order + "\"}"));
    }
}
