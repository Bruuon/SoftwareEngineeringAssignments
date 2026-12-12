package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.auth.IdentityHeaders;
import elm.point.service.PointLedgerService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point_mall;MODE=MySQL;DB_CLOSE_DELAY=-1",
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
@Sql({"/point-test-schema.sql", "/point-mall-test-schema.sql"})
class PointMallIT {

    private static final String GOODS = "/api/v1/points/mall/goods";
    private static final String REDEMPTIONS = "/api/v1/points/mall/redemptions";
    private static final String STORE = "演示轻食店";
    private static final String VOUCHER = "招牌甜品兑换券";

    @Autowired private PointLedgerService ledger;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    @BeforeEach
    void seed() {
        jdbc.update("""
                INSERT INTO point_goods (id, name, points_price, stock, enabled, pickup_location)
                VALUES (1, ?, 30, 2, TRUE, ?), (2, '已兑完', 20, 0, TRUE, ?),
                       (3, '已下架', 30, 2, FALSE, ?), (4, '尚未接入发放的红包', 20, 2, TRUE, NULL)
                """, VOUCHER, STORE, STORE, STORE);
    }

    @Test
    void onlyListsEnabledPickupGoodsAndRequiresCustomerIdentity() throws Exception {
        mvc.perform(get(GOODS)).andExpect(status().isUnauthorized());
        mvc.perform(get(GOODS).header(IdentityHeaders.USER_ID, "1")
                        .header(IdentityHeaders.USER_ROLE, "MERCHANT"))
                .andExpect(status().isForbidden());
        mvc.perform(get(GOODS).header(IdentityHeaders.USER_ID, "1")
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].name").value(VOUCHER))
                .andExpect(jsonPath("$.data[0].pickupLocation").value(STORE))
                .andExpect(jsonPath("$.data[1].stock").value(0));
    }

    @Test
    void redeemsByExpiryOnceAndOnlyShowsRecordsToOwner() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        ledger.earn(1, "ORDER", "LATER", 50, now.plusDays(5));
        ledger.earn(1, "ORDER", "EXPIRED", 90, now.minusDays(1));
        ledger.earn(1, "ORDER", "SOON", 20, now.plusDays(2));

        String response = redeem(1, 1, "same-request").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.points").value(30))
                .andExpect(jsonPath("$.data.pickupLocation").value(STORE))
                .andReturn().getResponse().getContentAsString();
        String voucherNo = json.readTree(response).path("data").path("redemptionNo").asText();
        assertThat(voucherNo).isNotBlank();

        jdbc.update("UPDATE point_goods SET enabled = FALSE WHERE id = 1");
        redeem(1, 1, "same-request").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.redemptionNo").value(voucherNo));
        redeem(1, 2, "same-request").andExpect(status().isConflict());

        assertThat(jdbc.queryForList("SELECT remaining FROM point_lots ORDER BY id", Integer.class))
                .containsExactly(40, 90, 0);
        assertThat(jdbc.queryForList("SELECT points FROM point_spend_allocations ORDER BY id", Integer.class))
                .containsExactly(20, 10);
        assertThat(jdbc.queryForList("""
                SELECT points FROM point_transactions WHERE tx_type = 'SPEND' AND source_type = 'MALL'
                """, Integer.class)).containsExactly(30);
        assertThat(stock(1)).isEqualTo(1);

        records(1).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].goodsName").value(VOUCHER))
                .andExpect(jsonPath("$.data.records[0].redemptionNo").value(voucherNo));
        records(2).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.records.length()").value(0));
    }

    @Test
    void insufficientUnexpiredPointsLeavesStockAndLedgerUnchanged() throws Exception {
        ledger.earn(1, "ORDER", "OLD", 150, LocalDateTime.now().minusDays(1));
        credit(1, 10);

        redeem(1, 1, "short").andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("可用积分不足"));

        assertNoSpends();
        assertThat(stock(1)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT balance FROM point_accounts WHERE user_id=1", Integer.class))
                .isEqualTo(160);
    }

    @Test
    void soldOutAndUnsupportedGoodsCannotSpendPoints() throws Exception {
        credit(1, 100);

        redeem(1, 2, "sold").andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("商品库存不足"));
        redeem(1, 4, "unsupported").andExpect(status().isNotFound());

        assertNoSpends();
        assertThat(jdbc.queryForObject("SELECT balance FROM point_accounts WHERE user_id=1", Integer.class))
                .isEqualTo(100);
    }

    @Test
    void rollsBackStockAndPointsIfVoucherCannotBeSaved() throws Exception {
        credit(1, 100);
        jdbc.execute("ALTER TABLE point_redemptions ADD CONSTRAINT reject_voucher CHECK (points <> 30)");

        redeem(1, 1, "fails-to-save").andExpect(status().isConflict());

        assertNoSpends();
        assertThat(stock(1)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT remaining FROM point_lots", Integer.class)).isEqualTo(100);
        assertThat(jdbc.queryForObject("SELECT balance FROM point_accounts", Integer.class)).isEqualTo(100);
    }

    @Test
    void twoBuyersCannotBothRedeemTheLastVoucher() throws Exception {
        credit(1, 90);
        credit(2, 90);
        jdbc.update("UPDATE point_goods SET stock=1 WHERE id=1");
        var pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> tasks = List.of(
                    () -> redeem(1, 1, "alice-last").andReturn().getResponse().getStatus(),
                    () -> redeem(2, 1, "bob-last").andReturn().getResponse().getStatus());
            var results = pool.invokeAll(tasks, 10, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(List.of(results.get(0).get(), results.get(1).get()))
                    .containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(stock(1)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_redemptions", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT balance FROM point_accounts", Integer.class))
                .containsExactlyInAnyOrder(60, 90);
    }

    private void credit(long userId, int points) {
        ledger.earn(userId, "ORDER", "CREDIT-" + userId, points, LocalDateTime.now().plusDays(2));
    }

    private int stock(long goodsId) {
        return jdbc.queryForObject("SELECT stock FROM point_goods WHERE id=?", Integer.class, goodsId);
    }

    private void assertNoSpends() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_redemptions", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_spend_allocations", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE tx_type='SPEND'", Integer.class))
                .isZero();
    }

    private ResultActions redeem(long userId, long goodsId, String requestId) throws Exception {
        return mvc.perform(post(REDEMPTIONS).header(IdentityHeaders.USER_ID, userId)
                .header(IdentityHeaders.USER_ROLE, "CUSTOMER").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"goodsId":%d,"requestId":"%s"}
                        """.formatted(goodsId, requestId)));
    }

    private ResultActions records(long userId) throws Exception {
        return mvc.perform(get(REDEMPTIONS).param("userId", "1")
                .header(IdentityHeaders.USER_ID, userId).header(IdentityHeaders.USER_ROLE, "CUSTOMER"));
    }
}
