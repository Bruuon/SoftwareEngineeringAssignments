package elm.wallet.controller;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.GlobalExceptionHandler;
import elm.common.auth.IdentityFilter;
import elm.wallet.service.*;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AdminWalletControllerSliceTest {
    private final WalletRuleServiceImpl rules = mock(WalletRuleServiceImpl.class);

    @org.junit.jupiter.api.BeforeEach
    void returnSavedRule() {
        org.mockito.Mockito.when(
                        rules.save(
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(1));
    }

    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(
                            new AdminWalletController(
                                    mock(VirtualWalletServiceImpl.class),
                                    rules,
                                    mock(WalletQuery.class),
                                    mock(WalletInterestJob.class)))
                    .setControllerAdvice(new GlobalExceptionHandler())
                    .addFilters(new IdentityFilter(new ObjectMapper()))
                    .build();

    @ParameterizedTest
    @CsvSource({
        "GET,/wallets",
        "GET,/wallet-rules",
        "POST,/wallet-rules",
        "PUT,/wallet-rules/1",
        "PATCH,/wallet-rules/1/status",
        "DELETE,/wallet-rules/1",
        "PATCH,/wallets/1/overdraft-limit",
        "POST,/wallets/accrue-interest"
    })
    void requiresAdministratorForEachOperation(String method, String path) throws Exception {
        for (String role : new String[] {"ADMIN", "CUSTOMER"}) {
            mvc.perform(
                            request(HttpMethod.valueOf(method), "/api/v1/admin" + path)
                                    .header("X-User-Id", 1)
                                    .header("X-User-Role", role)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"enabled\":true,\"limit\":300,\"kind\":\"RECHARGE_REWARD\"}"))
                    .andExpect(status().is("ADMIN".equals(role) ? 200 : 403));
        }
    }
}
