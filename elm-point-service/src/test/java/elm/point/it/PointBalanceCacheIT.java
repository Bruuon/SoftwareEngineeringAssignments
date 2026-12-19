package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.auth.IdentityHeaders;
import elm.point.job.PointExpiryJob;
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

/** 积分余额缓存：命中、入账/过期/签到后的失效，以及失效后必须回源。 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point_balance_cache;MODE=MySQL;DB_CLOSE_DELAY=-1",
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
        disabledReason = "未检测到本地 Redis（默认 127.0.0.1:6379），跳过积分余额缓存集成测试")
@AutoConfigureMockMvc
@Sql("/point-test-schema.sql")
class PointBalanceCacheIT {

    private static final String BALANCE = "/api/v1/points/balance";
    private static final String SIGN_IN = "/api/v1/points/sign-in";
    private static final String CACHE = "point-balance";
    private static final String HITS = "elm.cache.hits";
    private static final String MISSES = "elm.cache.misses";

    private static final LocalDateTime FUTURE = LocalDateTime.now().plusDays(30);

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PointLedgerService ledger;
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
    void repeatedBalanceReadUsesCachedValue() throws Exception {
        ledger.earn(7L, "ORDER", "BALANCE-CACHE-1", 50, FUTURE);
        double hitsBefore = counter(HITS);
        double missesBefore = counter(MISSES);

        balance(7L).andExpect(jsonPath("$.data.availablePoints").value(50));
        // 绕过服务直接改库：缓存有效时第二次查询不应看到这次改动
        jdbc.update("UPDATE point_lots SET remaining = 5");

        balance(7L).andExpect(jsonPath("$.data.availablePoints").value(50));

        assertThat(counter(HITS) - hitsBefore)
                .as("相同用户的第二次余额查询应命中缓存")
                .isEqualTo(1.0);
        assertThat(counter(MISSES) - missesBefore)
                .as("第一次余额查询应未命中缓存")
                .isEqualTo(1.0);
    }

    @Test
    void earningPointsRefreshesPreviouslyReadBalance() throws Exception {
        ledger.earn(7L, "ORDER", "BALANCE-EARN-1", 10, FUTURE);
        balance(7L).andExpect(jsonPath("$.data.availablePoints").value(10));
        double missesBefore = counter(MISSES);

        ledger.earn(7L, "ORDER", "BALANCE-EARN-2", 5, FUTURE);

        balance(7L).andExpect(jsonPath("$.data.availablePoints").value(15));
        assertThat(counter(MISSES) - missesBefore)
                .as("入账后旧余额缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
    }

    @Test
    void expiringLotsRefreshesPreviouslyReadBalance() throws Exception {
        ledger.earn(8L, "ORDER", "BALANCE-EXPIRE", 20, FUTURE);
        balance(8L).andExpect(jsonPath("$.data.availablePoints").value(20));
        double missesBefore = counter(MISSES);

        jdbc.update("UPDATE point_lots SET expires_at = ?", LocalDateTime.now().minusMinutes(1));
        expiry.expireDuePoints();

        balance(8L).andExpect(jsonPath("$.data.availablePoints").value(0));
        assertThat(counter(MISSES) - missesBefore)
                .as("批次过期作废后旧余额缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
    }

    @Test
    void dailySignInRefreshesPreviouslyReadBalance() throws Exception {
        jdbc.update("""
                INSERT INTO point_rules (rule_type, channel, earn_type, fixed_points, valid_days, enabled)
                VALUES ('EARN','ACTIVITY','FIXED',12,30,TRUE)
                """);
        ledger.earn(9L, "ORDER", "BALANCE-SIGN-IN-SEED", 1, FUTURE);
        balance(9L).andExpect(jsonPath("$.data.availablePoints").value(1));
        double missesBefore = counter(MISSES);

        mvc.perform(post(SIGN_IN).header(IdentityHeaders.USER_ID, "9")
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signedIn").value(true));

        balance(9L).andExpect(jsonPath("$.data.availablePoints").value(13));
        assertThat(counter(MISSES) - missesBefore)
                .as("每日签到入账后旧余额缓存失效，下一次查询必须回源")
                .isEqualTo(1.0);
    }

    private ResultActions balance(long userId) throws Exception {
        return mvc.perform(get(BALANCE).header(IdentityHeaders.USER_ID, Long.toString(userId))
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk());
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", CACHE).counter();
        return counter == null ? 0 : counter.count();
    }
}
