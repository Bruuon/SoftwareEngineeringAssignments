package elm.wallet.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.wallet.service.VirtualWalletServiceImpl;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

/** 钱包余额缓存：命中、各类余额变动后的失效回源，以及缓存键的账户与角色隔离。 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:wallet_balance_cache;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false",
    "elm.wallet-balance-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT:6379}",
    "spring.redis.database=6",
    // 首条命令要建连，Docker Desktop 的端口代理下 150ms 不够；这里只放宽测试环境的连接超时。
    "spring.redis.timeout=2s",
    "spring.redis.connect-timeout=2s"
})
@EnabledIf(
        value = "localRedisAvailable",
        disabledReason = "未检测到本地 Redis（默认 127.0.0.1:6379），跳过钱包余额缓存集成测试")
@AutoConfigureMockMvc
@Sql("/wallet-cache-test-schema.sql")
class WalletBalanceCacheIT {

    private static final String ME = "/api/v1/wallets/me";
    private static final String CACHE = "wallet-balance";
    private static final String HITS = "elm.cache.hits";
    private static final String MISSES = "elm.cache.misses";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private ObjectMapper json;
    @Autowired private MeterRegistry meters;
    @Autowired private VirtualWalletServiceImpl wallets;

    /** 缓存集成测试只在检测到本地 Redis 时执行；可用 ORDER_CACHE_TEST_REDIS_PORT 覆盖默认端口。 */
    static boolean localRedisAvailable() {
        String configured = System.getProperty("ORDER_CACHE_TEST_REDIS_PORT");
        if (configured == null) {
            configured = System.getenv("ORDER_CACHE_TEST_REDIS_PORT");
        }
        int port = configured == null || configured.isBlank() ? 6379 : Integer.parseInt(configured);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 300);
            return true;
        } catch (IOException unavailable) {
            return false;
        }
    }

    /** 余额缓存独占 db 6，但多次运行间旧键仍在；每个用例先清掉余额前缀，避免上一轮的余额串场。 */
    @BeforeEach
    void clearBalanceKeys() {
        Set<String> keys = redis.keys("wallet:balance:v1:*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    @Test
    void repeatedBalanceReadUsesCachedValue() throws Exception {
        recharge(7, "CUSTOMER", "10", "BALANCE-CACHE-1");
        double hitsBefore = counter(HITS);
        double missesBefore = counter(MISSES);

        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("10");

        // 绕过服务直接改库：缓存仍有效时第二次查询不应看到这次改动
        jdbc.update(
                "UPDATE virtual_wallets SET principal_balance = 99 WHERE owner_id = 7 AND owner_type = 'CUSTOMER'");

        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance"))
                .as("缓存有效期内余额查询不应回源数据库")
                .isEqualByComparingTo("10");
        assertThat(counter(HITS) - hitsBefore).as("同一账户的第二次余额查询应命中缓存").isEqualTo(1.0);
        assertThat(counter(MISSES) - missesBefore).as("第一次余额查询应未命中缓存").isEqualTo(1.0);
    }

    @Test
    void rechargeRefreshesPreviouslyReadBalance() throws Exception {
        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("0");
        double missesBefore = counter(MISSES);

        recharge(7, "CUSTOMER", "10", "BALANCE-RECHARGE");

        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("10");
        assertThat(counter(MISSES) - missesBefore).as("充值后旧余额缓存失效，下一次查询必须回源").isEqualTo(1.0);
    }

    @Test
    void withdrawalRefreshesPreviouslyReadBalance() throws Exception {
        recharge(7, "CUSTOMER", "10", "BALANCE-WITHDRAW-SEED");
        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("10");
        double missesBefore = counter(MISSES);

        mvc.perform(
                        post(ME + "/withdrawals")
                                .header("X-User-Id", 7)
                                .header("X-User-Role", "CUSTOMER")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"amount":3,"bankCardNo":"demo-card","requestNo":"BALANCE-WITHDRAW"}
                                        """))
                .andExpect(status().isOk());

        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("7");
        assertThat(counter(MISSES) - missesBefore).as("提现后旧余额缓存失效，下一次查询必须回源").isEqualTo(1.0);
    }

    @Test
    void orderPaymentRefreshesBothSidesOfThePayment() throws Exception {
        recharge(7, "CUSTOMER", "10", "BALANCE-PAY-SEED");
        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("10");
        assertThat(amount(wallet(8, "MERCHANT"), "frozenBalance")).isEqualByComparingTo("0");
        double missesBefore = counter(MISSES);

        wallets.payOrderEscrow("balance-pay-1", 7, 8, new BigDecimal("1"));

        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("9");
        assertThat(amount(wallet(8, "MERCHANT"), "frozenBalance")).isEqualByComparingTo("1");
        assertThat(counter(MISSES) - missesBefore).as("支付后买卖双方的余额缓存都应失效").isEqualTo(2.0);
    }

    @Test
    void refundRestoresBuyerBalanceAndMerchantFrozen() throws Exception {
        recharge(7, "CUSTOMER", "10", "BALANCE-REFUND-SEED");
        wallets.payOrderEscrow("balance-refund-1", 7, 8, new BigDecimal("1"));
        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("9");
        assertThat(amount(wallet(8, "MERCHANT"), "frozenBalance")).isEqualByComparingTo("1");
        double missesBefore = counter(MISSES);

        wallets.refundOrderEscrow("balance-refund-1");

        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("10");
        assertThat(amount(wallet(8, "MERCHANT"), "frozenBalance")).isEqualByComparingTo("0");
        assertThat(counter(MISSES) - missesBefore).as("退款回补后买卖双方的余额缓存都应失效").isEqualTo(2.0);
    }

    @Test
    void bonusRewardAndBonusPaymentRefreshBalance() throws Exception {
        // 满 100 送 5 的红包（赠金）规则写在 wallet-cache-test-schema.sql 里
        recharge(7, "CUSTOMER", "100", "BALANCE-BONUS-SEED");
        assertThat(amount(wallet(7, "CUSTOMER"), "bonusBalance")).isEqualByComparingTo("5");
        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("100");
        double missesBefore = counter(MISSES);

        wallets.payOrderEscrow("balance-bonus-1", 7, 8, new BigDecimal("5"));

        JsonNode paid = wallet(7, "CUSTOMER");
        assertThat(amount(paid, "bonusBalance")).as("红包抵扣后赠金余额应清零").isEqualByComparingTo("0");
        assertThat(amount(paid, "principalBalance")).isEqualByComparingTo("100");
        assertThat(counter(MISSES) - missesBefore).as("红包抵扣后旧余额缓存失效，下一次查询必须回源").isEqualTo(1.0);
    }

    @Test
    void overdraftPaymentAndRepaymentRefreshBalance() throws Exception {
        wallet(7, "CUSTOMER");
        jdbc.update(
                "UPDATE virtual_wallets SET overdraft_limit = 500 WHERE owner_id = 7 AND owner_type = 'CUSTOMER'");
        recharge(7, "CUSTOMER", "10", "BALANCE-OVERDRAFT-SEED");
        wallets.payOrderEscrow("balance-overdraft-1", 7, 8, new BigDecimal("30"));
        assertThat(amount(wallet(7, "CUSTOMER"), "usedOverdraft")).isEqualByComparingTo("20");
        double missesBefore = counter(MISSES);

        mvc.perform(
                        post(ME + "/repayments")
                                .header("X-User-Id", 7)
                                .header("X-User-Role", "CUSTOMER")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"amount":5,"requestNo":"BALANCE-REPAY"}
                                        """))
                .andExpect(status().isOk());

        JsonNode repaid = wallet(7, "CUSTOMER");
        assertThat(amount(repaid, "usedOverdraft")).isEqualByComparingTo("15");
        assertThat(amount(repaid, "accruedInterest")).isEqualByComparingTo("0");
        assertThat(counter(MISSES) - missesBefore).as("还款后旧余额缓存失效，下一次查询必须回源").isEqualTo(1.0);
    }

    @Test
    void vipActivationRefreshesOverdraftLimit() throws Exception {
        assertThat(amount(wallet(7, "CUSTOMER"), "overdraftLimit")).isEqualByComparingTo("0");
        double missesBefore = counter(MISSES);

        mvc.perform(post(ME + "/vip").header("X-User-Id", 7).header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk());

        JsonNode vip = wallet(7, "CUSTOMER");
        assertThat(vip.path("vipFlag").asBoolean()).as("开通 VIP 后余额里的 vipFlag 应刷新").isTrue();
        assertThat(amount(vip, "overdraftLimit")).isEqualByComparingTo("500");
        assertThat(counter(MISSES) - missesBefore).as("开通 VIP 后旧余额缓存失效，下一次查询必须回源").isEqualTo(1.0);
    }

    @Test
    void adminLimitChangeRefreshesBalance() throws Exception {
        long walletId = wallet(7, "CUSTOMER").path("id").asLong();
        double missesBefore = counter(MISSES);

        mvc.perform(
                        patch("/api/v1/admin/wallets/" + walletId + "/overdraft-limit")
                                .header("X-User-Id", 1)
                                .header("X-User-Role", "ADMIN")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"limit":200}
                                        """))
                .andExpect(status().isOk());

        assertThat(amount(wallet(7, "CUSTOMER"), "overdraftLimit")).isEqualByComparingTo("200");
        assertThat(counter(MISSES) - missesBefore).as("后台调整透支额度后旧余额缓存失效，下一次查询必须回源").isEqualTo(1.0);
    }

    @Test
    void interestAccrualRefreshesBalance() throws Exception {
        wallet(7, "CUSTOMER");
        jdbc.update(
                "UPDATE virtual_wallets SET overdraft_limit = 500 WHERE owner_id = 7 AND owner_type = 'CUSTOMER'");
        recharge(7, "CUSTOMER", "10", "BALANCE-ACCRUAL-SEED");
        wallets.payOrderEscrow("balance-accrual-1", 7, 8, new BigDecimal("30"));
        assertThat(amount(wallet(7, "CUSTOMER"), "accruedInterest")).isEqualByComparingTo("0");
        // 让透支早于免息期，日终计息才会有金额
        jdbc.update(
                "UPDATE virtual_wallets SET overdraft_since = ? WHERE owner_id = 7 AND owner_type = 'CUSTOMER'",
                LocalDateTime.now().minusDays(30));
        double missesBefore = counter(MISSES);

        mvc.perform(
                        post("/api/v1/admin/wallets/accrue-interest")
                                .header("X-User-Id", 1)
                                .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk());

        assertThat(amount(wallet(7, "CUSTOMER"), "accruedInterest"))
                .as("计提透支利息后余额里的应计利息应刷新")
                .isGreaterThan(BigDecimal.ZERO);
        assertThat(counter(MISSES) - missesBefore).as("计息后旧余额缓存失效，下一次查询必须回源").isEqualTo(1.0);
    }

    @Test
    void cacheKeysAreIsolatedByOwnerAndRole() throws Exception {
        recharge(7, "CUSTOMER", "10", "BALANCE-ISOLATION");
        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance")).isEqualByComparingTo("10");
        assertThat(amount(wallet(7, "MERCHANT"), "principalBalance")).isEqualByComparingTo("0");

        jdbc.update(
                "UPDATE virtual_wallets SET principal_balance = 99 WHERE owner_id = 7 AND owner_type = 'CUSTOMER'");

        assertThat(amount(wallet(7, "CUSTOMER"), "principalBalance"))
                .as("顾客角色的余额缓存不应串到商家角色")
                .isEqualByComparingTo("10");
        assertThat(amount(wallet(7, "MERCHANT"), "principalBalance")).isEqualByComparingTo("0");
    }

    private void recharge(long owner, String role, String amount, String requestNo)
            throws Exception {
        mvc.perform(
                        post(ME + "/recharges")
                                .header("X-User-Id", owner)
                                .header("X-User-Role", role)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"amount":%s,"requestNo":"%s"}
                                        """
                                                .formatted(amount, requestNo)))
                .andExpect(status().isOk());
    }

    private JsonNode wallet(long owner, String role) throws Exception {
        String body =
                mvc.perform(get(ME).header("X-User-Id", owner).header("X-User-Role", role))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(body).path("data").path("balance");
    }

    private static BigDecimal amount(JsonNode balance, String field) {
        return new BigDecimal(balance.path(field).asText());
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", CACHE).counter();
        return counter == null ? 0 : counter.count();
    }
}
