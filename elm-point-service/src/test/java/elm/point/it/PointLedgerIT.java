package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.auth.IdentityHeaders;
import elm.point.service.PointLedgerService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "spring.autoconfigure.exclude=org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration",
    "elm.points.expiry.cron=-",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false"
})
@AutoConfigureMockMvc
@Sql("/point-test-schema.sql")
class PointLedgerIT {

    private static final LocalDateTime EXPIRY = LocalDateTime.of(2027, 12, 31, 0, 0);
    @Test
    void signInAwardsConfiguredPointsOnceAndReportsTodaysResult() throws Exception {
        jdbc.update("""
                INSERT INTO point_rules (rule_type, channel, earn_type, fixed_points, valid_days, enabled)
                VALUES ('EARN','ACTIVITY','FIXED',12,30,TRUE)
                """);
        String path = "/api/v1/points/sign-in";
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
        mvc.perform(post(path).header(IdentityHeaders.USER_ID, "1")
                .header(IdentityHeaders.USER_ROLE, "MERCHANT")).andExpect(status().isForbidden());
        mvc.perform(get(path).header(IdentityHeaders.USER_ID, "1")
                .header(IdentityHeaders.USER_ROLE, "CUSTOMER")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signedIn").value(false));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(path).header(IdentityHeaders.USER_ID, "1")
                    .header(IdentityHeaders.USER_ROLE, "CUSTOMER")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.signedIn").value(true))
                    .andExpect(jsonPath("$.data.points").value(12));
        }
        assertThat(jdbc.queryForList("SELECT points FROM point_transactions WHERE source_type='SIGN_IN'", Integer.class))
                .containsExactly(12);
        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots", Integer.class)).containsExactly(12);
        mvc.perform(get(path).header(IdentityHeaders.USER_ID, "2")
                .header(IdentityHeaders.USER_ROLE, "CUSTOMER")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signedIn").value(false));
    }

    @Test
    void inactiveSignInRuleDoesNotCreateLedgerEntries() throws Exception {
        mvc.perform(post("/api/v1/points/sign-in").header(IdentityHeaders.USER_ID, "1")
                .header(IdentityHeaders.USER_ROLE, "CUSTOMER")).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions", Integer.class)).isZero();
    }

    private static final String TRANSACTIONS = "/api/v1/points/transactions";

    @Autowired private PointLedgerService ledger;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;

    @Test
    void earnPersistsAccountLotsAndRunningBalance() {
        ledger.earn(1L, "ORDER", "ORD-1", 50, EXPIRY);
        ledger.earn(1L, "ORDER", "ORD-2", 20, EXPIRY.plusDays(1));

        assertThat(jdbc.queryForList(
                "SELECT balance FROM point_accounts WHERE user_id = 1", Integer.class)).containsExactly(70);
        assertThat(jdbc.queryForList(
                "SELECT total_earned FROM point_accounts WHERE user_id = 1", Integer.class)).containsExactly(70);
        assertThat(jdbc.queryForList("""
                SELECT l.remaining FROM point_lots l
                JOIN point_accounts a ON a.id = l.account_id
                WHERE a.user_id = 1 ORDER BY l.id
                """, Integer.class)).containsExactly(50, 20);
        assertThat(jdbc.queryForList("""
                SELECT expires_at FROM point_lots WHERE source_no = 'ORD-1'
                """, LocalDateTime.class)).containsExactly(EXPIRY);
        assertThat(jdbc.queryForList("""
                SELECT balance_after FROM point_transactions WHERE user_id = 1 ORDER BY id
                """, Integer.class)).containsExactly(50, 70);
    }

    @Test
    void transactionInsertFailureRollsBackAccountAndLot() {
        jdbc.execute("ALTER TABLE point_transactions ADD CONSTRAINT reject_test_earn CHECK (points <> 13)");
        ledger.earn(1L, "ORDER", "ORD-1", 50, EXPIRY);

        assertThatThrownBy(() -> ledger.earn(1L, "ORDER", "ORD-2", 13, EXPIRY))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(jdbc.queryForList(
                "SELECT balance FROM point_accounts WHERE user_id = 1", Integer.class)).containsExactly(50);
        assertThat(jdbc.queryForList(
                "SELECT total_earned FROM point_accounts WHERE user_id = 1", Integer.class)).containsExactly(50);
        assertThat(jdbc.queryForList("SELECT source_no FROM point_lots", String.class))
                .containsExactly("ORD-1");
        assertThat(jdbc.queryForList("SELECT points FROM point_transactions", Integer.class))
                .containsExactly(50);
    }

    @Test
    void transactionsPagesOnlyTheAuthenticatedCustomersRecords() throws Exception {
        ledger.earn(1L, "ORDER", "ORD-A1", 50, EXPIRY);
        ledger.earn(2L, "ORDER", "ORD-B1", 99, EXPIRY);
        ledger.earn(1L, "ORDER", "ORD-A2", 20, EXPIRY);

        mvc.perform(get(TRANSACTIONS).param("userId", "2").param("pageSize", "1")
                        .header(IdentityHeaders.USER_ID, "1").header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].points").value(20))
                .andExpect(jsonPath("$.data.records[0].balanceAfter").value(70));

        mvc.perform(get(TRANSACTIONS).param("page", "2").param("pageSize", "1")
                        .header(IdentityHeaders.USER_ID, "1").header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].points").value(50));
    }

    @Test
    void balanceOnlyCountsTheAuthenticatedCustomersUnexpiredPoints() throws Exception {
        ledger.earn(1L, "ORDER", "ORD-A1", 50, LocalDateTime.now().plusDays(30));
        ledger.earn(1L, "ORDER", "ORD-A2", 20, LocalDateTime.now().minusDays(1));
        ledger.earn(2L, "ORDER", "ORD-B1", 99, LocalDateTime.now().plusDays(30));

        mvc.perform(get("/api/v1/points/balance").param("userId", "2")
                        .header(IdentityHeaders.USER_ID, "1").header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availablePoints").value(50));
        assertThat(jdbc.queryForObject("SELECT balance FROM point_accounts WHERE user_id = 1", Integer.class))
                .isEqualTo(70);
    }

    @Test
    void balanceRequiresCustomerIdentityAndReturnsZeroWithoutOpeningAnAccount() throws Exception {
        mvc.perform(get("/api/v1/points/balance")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/points/balance")
                        .header(IdentityHeaders.USER_ID, "1").header(IdentityHeaders.USER_ROLE, "MERCHANT"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/points/balance")
                        .header(IdentityHeaders.USER_ID, "99").header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availablePoints").value(0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_accounts", Long.class)).isZero();
    }

    @Test
    void transactionsRequiresCustomerIdentity() throws Exception {
        mvc.perform(get(TRANSACTIONS)).andExpect(status().isUnauthorized());
        mvc.perform(get(TRANSACTIONS)
                        .header(IdentityHeaders.USER_ID, "1").header(IdentityHeaders.USER_ROLE, "MERCHANT"))
                .andExpect(status().isForbidden());
    }
}
