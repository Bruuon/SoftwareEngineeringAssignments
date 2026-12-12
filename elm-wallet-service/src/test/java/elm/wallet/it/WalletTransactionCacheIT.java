package elm.wallet.it;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:wallet_cache;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false",
    "elm.wallet-transaction-cache.enabled=true"
})
@AutoConfigureMockMvc
@Sql("/wallet-cache-test-schema.sql")
class WalletTransactionCacheIT {

    private static final String ME = "/api/v1/wallets/me";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void repeatedReadReturnsCachedPage() throws Exception {
        recharge("initial");
        transactions(7, "CUSTOMER", "").andExpect(jsonPath("$.data.records[0].status").value("SUCCESS"));
        jdbc.update("UPDATE wallet_transactions SET status = 'FROZEN' WHERE tx_type = 'RECHARGE'");

        transactions(7, "CUSTOMER", "").andExpect(jsonPath("$.data.records[0].status").value("SUCCESS"));
    }

    @Test
    void accountRolePaginationAndTypeAreIsolated() throws Exception {
        recharge("first");
        recharge("second");

        transactions(7, "CUSTOMER", "").andExpect(jsonPath("$.data.total").value(2));
        transactions(8, "CUSTOMER", "").andExpect(jsonPath("$.data.total").value(0));
        transactions(7, "MERCHANT", "").andExpect(jsonPath("$.data.total").value(0));
        transactions(7, "CUSTOMER", "?txType=WITHDRAW").andExpect(jsonPath("$.data.total").value(0));
        transactions(7, "CUSTOMER", "?txType=RECHARGE&page=2&pageSize=1")
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.records.length()").value(1));
    }

    @Test
    void rechargeRefreshesPreviouslyReadPages() throws Exception {
        transactions(7, "CUSTOMER", "").andExpect(jsonPath("$.data.total").value(0));
        transactions(7, "CUSTOMER", "?txType=RECHARGE").andExpect(jsonPath("$.data.total").value(0));

        recharge("new-funds");

        transactions(7, "CUSTOMER", "").andExpect(jsonPath("$.data.total").value(1));
        transactions(7, "CUSTOMER", "?txType=RECHARGE").andExpect(jsonPath("$.data.total").value(1));
    }

    private void recharge(String requestNo) throws Exception {
        mvc.perform(post(ME + "/recharges").header("X-User-Id", 7).header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":10,"requestNo":"%s"}
                                """.formatted(requestNo)))
                .andExpect(status().isOk());
    }

    private ResultActions transactions(long owner, String role, String query) throws Exception {
        return mvc.perform(get(ME + "/transactions" + query)
                        .header("X-User-Id", owner).header("X-User-Role", role))
                .andExpect(status().isOk());
    }
}
