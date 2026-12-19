package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.auth.IdentityHeaders;
import elm.point.service.PointLedgerService;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

/** Redis 不可达时，余额与流水两条读路径的缓存读失败都要计数，而不是只写日志。 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point_cache_failure;MODE=MySQL;DB_CLOSE_DELAY=-1",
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
    "spring.redis.port=6399",
    "spring.redis.database=3"
})
@AutoConfigureMockMvc
@Sql("/point-test-schema.sql")
class PointCacheFailureMetricsIT {

    private static final String READ_FAILURES = "elm.cache.read.failures";
    private static final LocalDateTime FUTURE = LocalDateTime.now().plusDays(30);

    @Autowired private MockMvc mvc;
    @Autowired private PointLedgerService ledger;
    @Autowired private MeterRegistry meters;

    @Test
    void failedBalanceCacheReadsAreCounted() throws Exception {
        ledger.earn(7L, "ORDER", "FAIL-BALANCE", 30, FUTURE);
        double readFailures = counter("point-balance");

        mvc.perform(get("/api/v1/points/balance")
                        .header(IdentityHeaders.USER_ID, "7")
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk());

        assertThat(counter("point-balance") - readFailures)
                .as("Redis 不可达时余额缓存读失败应计数，且查询仍返回数据库结果")
                .isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void failedTransactionCacheReadsAreCounted() throws Exception {
        ledger.earn(7L, "ORDER", "FAIL-TRANSACTIONS", 30, FUTURE);
        double readFailures = counter("point-transactions");

        mvc.perform(get("/api/v1/points/transactions")
                        .header(IdentityHeaders.USER_ID, "7")
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk());

        assertThat(counter("point-transactions") - readFailures)
                .as("Redis 不可达时流水缓存读失败应计数，且查询仍返回数据库结果")
                .isGreaterThanOrEqualTo(1.0);
    }

    private double counter(String cache) {
        Counter counter = meters.find(READ_FAILURES).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }
}
