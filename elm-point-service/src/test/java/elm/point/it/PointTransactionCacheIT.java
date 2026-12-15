package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.api.dto.PointDeduction;
import elm.common.auth.IdentityHeaders;
import elm.point.job.PointExpiryJob;
import elm.point.service.PointDeductionService;
import elm.point.service.PointLedgerService;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 积分流水分页缓存：分页/用户隔离、命中，以及各类积分变动后的失效。 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point_transaction_cache;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "spring.autoconfigure.exclude=org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false",
    "elm.points.expiry.cron=-",
    "elm.point-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT:6379}",
    "spring.redis.database=3"
})
@EnabledIf(
        value = "localRedisAvailable",
        disabledReason = "未检测到本地 Redis（默认 127.0.0.1:6379），跳过积分流水缓存集成测试")
@AutoConfigureMockMvc
@Sql("/point-test-schema.sql")
class PointTransactionCacheIT {

    private static final String TRANSACTIONS = "/api/v1/points/transactions";
    private static final String BALANCE = "/api/v1/points/balance";
    private static final String SIGN_IN = "/api/v1/points/sign-in";
    private static final String BALANCE_CACHE = "point-balance";
    private static final String TRANSACTION_CACHE = "point-transactions";
    private static final String HITS = "elm.cache.hits";
    private static final String MISSES = "elm.cache.misses";

    private static final LocalDateTime FUTURE = LocalDateTime.now().plusDays(30);

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PointLedgerService ledger;
    @Autowired private PointDeductionService deductions;
    @Autowired private PointExpiryJob expiry;
    @Autowired private MeterRegistry meters;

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

    @Test
    void repeatedTransactionReadUsesCachedPage() throws Exception {
        ledger.earn(7L, "ORDER", "TX-CACHE-1", 50, FUTURE);
        double hitsBefore = counter(HITS, TRANSACTION_CACHE);
        double missesBefore = counter(MISSES, TRANSACTION_CACHE);

        transactions(7L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].points").value(50));
        // 绕过服务直接改库：缓存有效时第二次查询不应看到这次改动
        jdbc.update("UPDATE point_transactions SET points = 999");

        transactions(7L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].points").value(50));

        assertThat(counter(HITS, TRANSACTION_CACHE) - hitsBefore)
                .as("相同条件的第二次流水查询应命中缓存")
                .isEqualTo(1.0);
        assertThat(counter(MISSES, TRANSACTION_CACHE) - missesBefore)
                .as("第一次流水查询应未命中缓存")
                .isEqualTo(1.0);
    }

    @Test
    void paginationAndUserScopedReadsStayIsolated() throws Exception {
        ledger.earn(7L, "ORDER", "TX-PAGE-1", 10, FUTURE);
        ledger.earn(7L, "ORDER", "TX-PAGE-2", 20, FUTURE);
        ledger.earn(8L, "ORDER", "TX-PAGE-3", 30, FUTURE);
        double hitsBefore = counter(HITS, TRANSACTION_CACHE);
        double missesBefore = counter(MISSES, TRANSACTION_CACHE);

        transactions(7L, 1, 1)
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].points").value(20));
        transactions(7L, 1, 1)
                .andExpect(jsonPath("$.data.records[0].points").value(20));
        transactions(7L, 2, 1)
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.records[0].points").value(10));
        transactions(8L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].points").value(30));

        assertThat(counter(HITS, TRANSACTION_CACHE) - hitsBefore)
                .as("重复的同一页查询应命中缓存")
                .isEqualTo(1.0);
        assertThat(counter(MISSES, TRANSACTION_CACHE) - missesBefore)
                .as("不同用户或不同页码的三次查询都应未命中")
                .isEqualTo(3.0);
    }

    @Test
    void earningPointsRefreshesPreviouslyReadPages() throws Exception {
        ledger.earn(7L, "ORDER", "TX-EARN-1", 10, FUTURE);
        transactions(7L, 1, 10).andExpect(jsonPath("$.data.total").value(1));
        double missesBefore = counter(MISSES, TRANSACTION_CACHE);

        ledger.earn(7L, "ORDER", "TX-EARN-2", 5, FUTURE);

        transactions(7L, 1, 10).andExpect(jsonPath("$.data.total").value(2));
        assertThat(counter(MISSES, TRANSACTION_CACHE) - missesBefore)
                .as("入账后旧流水缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
    }

    @Test
    void orderDeductionAndRefundRefreshBothReadPaths() throws Exception {
        jdbc.update("""
                INSERT INTO point_rules (rule_type, channel, valid_days, points_per_yuan,
                                         max_deduct_ratio, enabled)
                VALUES ('DEDUCT','ORDER',365,100,0.50,TRUE)
                """);
        ledger.earn(7L, "ORDER", "TX-DEDUCT-SEED", 100, FUTURE);
        balance(7L).andExpect(jsonPath("$.data.availablePoints").value(100));
        transactions(7L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].txType").value("EARN"));

        double balanceMisses = counter(MISSES, BALANCE_CACHE);
        double transactionMisses = counter(MISSES, TRANSACTION_CACHE);

        deductions.deduct(new PointDeduction("TX-CACHE-DEDUCT", 7L, 100L, Integer.MAX_VALUE));

        balance(7L).andExpect(jsonPath("$.data.availablePoints").value(50));
        transactions(7L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records[0].txType").value("SPEND"));
        assertThat(counter(MISSES, BALANCE_CACHE) - balanceMisses)
                .as("订单抵扣后旧余额缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
        assertThat(counter(MISSES, TRANSACTION_CACHE) - transactionMisses)
                .as("订单抵扣后旧流水缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);

        balanceMisses = counter(MISSES, BALANCE_CACHE);
        transactionMisses = counter(MISSES, TRANSACTION_CACHE);

        deductions.refund("TX-CACHE-DEDUCT");

        balance(7L).andExpect(jsonPath("$.data.availablePoints").value(100));
        transactions(7L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records[0].txType").value("REFUND"));
        assertThat(counter(MISSES, BALANCE_CACHE) - balanceMisses)
                .as("积分退回后旧余额缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
        assertThat(counter(MISSES, TRANSACTION_CACHE) - transactionMisses)
                .as("积分退回后旧流水缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
    }

    @Test
    void expiringLotsRefreshPreviouslyReadPages() throws Exception {
        ledger.earn(7L, "ORDER", "TX-EXPIRE", 20, FUTURE);
        transactions(7L, 1, 10).andExpect(jsonPath("$.data.total").value(1));
        double transactionMisses = counter(MISSES, TRANSACTION_CACHE);

        jdbc.update("UPDATE point_lots SET expires_at = ?", LocalDateTime.now().minusMinutes(1));
        expiry.expireDuePoints();

        transactions(7L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records[0].txType").value("EXPIRE"));
        assertThat(counter(MISSES, TRANSACTION_CACHE) - transactionMisses)
                .as("批次过期作废后旧流水缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
    }

    @Test
    void dailySignInRefreshesBothReadPaths() throws Exception {
        jdbc.update("""
                INSERT INTO point_rules (rule_type, channel, earn_type, fixed_points, valid_days, enabled)
                VALUES ('EARN','ACTIVITY','FIXED',12,30,TRUE)
                """);
        ledger.earn(9L, "ORDER", "TX-SIGN-IN-SEED", 5, FUTURE);
        balance(9L).andExpect(jsonPath("$.data.availablePoints").value(5));
        transactions(9L, 1, 10).andExpect(jsonPath("$.data.total").value(1));
        double balanceMisses = counter(MISSES, BALANCE_CACHE);
        double transactionMisses = counter(MISSES, TRANSACTION_CACHE);

        mvc.perform(post(SIGN_IN).header(IdentityHeaders.USER_ID, "9")
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signedIn").value(true))
                .andExpect(jsonPath("$.data.points").value(12));

        balance(9L).andExpect(jsonPath("$.data.availablePoints").value(17));
        transactions(9L, 1, 10)
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records[0].sourceType").value("SIGN_IN"));
        assertThat(counter(MISSES, BALANCE_CACHE) - balanceMisses)
                .as("签到入账后旧余额缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
        assertThat(counter(MISSES, TRANSACTION_CACHE) - transactionMisses)
                .as("签到入账后旧流水缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
    }

    private ResultActions balance(long userId) throws Exception {
        return mvc.perform(get(BALANCE).header(IdentityHeaders.USER_ID, Long.toString(userId))
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk());
    }

    private ResultActions transactions(long userId, int page, int pageSize) throws Exception {
        return mvc.perform(get(TRANSACTIONS).param("page", Integer.toString(page))
                        .param("pageSize", Integer.toString(pageSize))
                        .header(IdentityHeaders.USER_ID, Long.toString(userId))
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk());
    }

    private double counter(String name, String cache) {
        Counter counter = meters.find(name).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }
}
