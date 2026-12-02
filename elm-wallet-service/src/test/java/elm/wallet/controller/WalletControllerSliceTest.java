package elm.wallet.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.GlobalExceptionHandler;
import elm.common.auth.IdentityFilter;
import elm.wallet.service.VirtualWalletServiceImpl;
import elm.wallet.service.WalletQuery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class WalletControllerSliceTest {
    private final VirtualWalletServiceImpl wallets = mock(VirtualWalletServiceImpl.class);
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new WalletController(wallets, mock(WalletQuery.class)))
                    .setControllerAdvice(new GlobalExceptionHandler())
                    .addFilters(new IdentityFilter(new ObjectMapper()))
                    .build();
    private static final String ME = "/api/v1/wallets/me";

    @org.junit.jupiter.api.BeforeEach
    void prepareReceipt() {
        var receipt = new elm.wallet.entity.WalletTransaction();
        receipt.setAmount(java.math.BigDecimal.TEN);
        receipt.setFeeAmount(java.math.BigDecimal.ZERO);
        when(wallets.recharge(anyLong(), anyString(), any(), any())).thenReturn(receipt);
        when(wallets.withdraw(anyLong(), anyString(), any(), any(), any())).thenReturn(receipt);
    }

    @ParameterizedTest
    @CsvSource({"CUSTOMER,''", "MERCHANT,''", "CUSTOMER,/transactions"})
    void ownerCanRead(String role, String suffix) throws Exception {
        mvc.perform(get(ME + suffix).header("X-User-Id", 7).header("X-User-Role", role))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
    }

    @ParameterizedTest
    @CsvSource({
        "recharges,CUSTOMER",
        "withdrawals,MERCHANT",
        "repayments,CUSTOMER",
        "vip,CUSTOMER"
    })
    void ownerCanSubmit(String action, String role) throws Exception {
        mvc.perform(
                        post(ME + "/" + action)
                                .header("X-User-Id", 7)
                                .header("X-User-Role", role)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"amount\":10,\"bankCardNo\":\"demo\",\"requestNo\":\"r1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
        switch (action) {
            case "vip" -> verify(wallets).activateVip(7);
            case "repayments" -> verify(wallets).repay(eq(7L), any(), eq("r1"));
            case "recharges" -> verify(wallets).recharge(eq(7L), eq(role), any(), eq("r1"));
            case "withdrawals" ->
                    verify(wallets).withdraw(eq(7L), eq(role), any(), eq("demo"), eq("r1"));
        }
    }

    @Test
    void rejectsAdminAndAnonymousReadAndMerchantVip() throws Exception {
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
        mvc.perform(get(ME).header("X-User-Id", 1).header("X-User-Role", "ADMIN"))
                .andExpect(status().isForbidden());
        mvc.perform(post(ME + "/vip").header("X-User-Id", 7).header("X-User-Role", "MERCHANT"))
                .andExpect(status().isForbidden());
    }
}
