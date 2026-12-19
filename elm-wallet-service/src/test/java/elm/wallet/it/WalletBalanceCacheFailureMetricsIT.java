package elm.wallet.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

/** Redis 不可达时，钱包余额缓存读失败要计数并回源数据库。 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:wallet_balance_cache_failure;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false",
    "elm.wallet-balance-cache.enabled=true",
    "spring.redis.port=6399",
    "spring.redis.database=6"
})
@AutoConfigureMockMvc
@Sql("/wallet-cache-test-schema.sql")
class WalletBalanceCacheFailureMetricsIT {

    private static final String ME = "/api/v1/wallets/me";

    @Autowired private MockMvc mvc;
    @Autowired private MeterRegistry meters;

    @Test
    void failedBalanceCacheReadsAreCounted() throws Exception {
        recharge("initial");
        double readFailures = counter("elm.cache.read.failures");
        double hits = counter("elm.cache.hits");

        mvc.perform(get(ME).header("X-User-Id", 7).header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk());

        assertThat(counter("elm.cache.read.failures") - readFailures)
                .as("钱包余额缓存读失败应计数")
                .isGreaterThanOrEqualTo(1.0);
        assertThat(counter("elm.cache.hits") - hits).as("Redis 不可达时不应记命中").isZero();
    }

    private void recharge(String requestNo) throws Exception {
        mvc.perform(
                        post(ME + "/recharges")
                                .header("X-User-Id", 7)
                                .header("X-User-Role", "CUSTOMER")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"amount":10,"requestNo":"%s"}
                                        """
                                                .formatted(requestNo)))
                .andExpect(status().isOk());
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", "wallet-balance").counter();
        return counter == null ? 0 : counter.count();
    }
}
