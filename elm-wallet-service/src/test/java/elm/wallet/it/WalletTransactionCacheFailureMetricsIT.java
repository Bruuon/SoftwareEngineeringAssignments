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

/** Redis 不可达时，交易流水缓存读失败要计数。 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:wallet_cache_failure;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false",
    "elm.wallet-transaction-cache.enabled=true",
    "spring.redis.port=6399"
})
@AutoConfigureMockMvc
@Sql("/wallet-cache-test-schema.sql")
class WalletTransactionCacheFailureMetricsIT {

    private static final String ME = "/api/v1/wallets/me";

    @Autowired private MockMvc mvc;
    @Autowired private MeterRegistry meters;

    @Test
    void failedTransactionCacheReadsAreCounted() throws Exception {
        recharge("initial");
        double readFailures = counter();

        transactions().andExpect(status().isOk());

        assertThat(counter() - readFailures)
                .as("交易流水缓存读失败应计数")
                .isGreaterThanOrEqualTo(1.0);
    }

    private void recharge(String requestNo) throws Exception {
        mvc.perform(post(ME + "/recharges").header("X-User-Id", 7).header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":10,"requestNo":"%s"}
                                """.formatted(requestNo)))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions transactions() throws Exception {
        return mvc.perform(get(ME + "/transactions")
                .header("X-User-Id", 7).header("X-User-Role", "CUSTOMER"));
    }

    private double counter() {
        Counter counter =
                meters.find("elm.cache.read.failures").tag("cache", "wallet-transactions").counter();
        return counter == null ? 0 : counter.count();
    }
}
