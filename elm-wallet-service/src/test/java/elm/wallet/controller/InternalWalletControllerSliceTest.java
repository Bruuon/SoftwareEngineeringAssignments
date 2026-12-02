package elm.wallet.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.wallet.service.VirtualWalletServiceImpl;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

class InternalWalletControllerSliceTest {
    private final VirtualWalletServiceImpl wallets = mock(VirtualWalletServiceImpl.class);
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new InternalWalletController(wallets)).build();

    @ParameterizedTest
    @ValueSource(strings = {"escrow-pay", "escrow-settle", "escrow-refund"})
    void delegatesByOrderNumber(String action) throws Exception {
        mvc.perform(
                        post("/internal/wallets/" + action)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"orderNo\":\"A1\",\"buyerId\":7,\"merchantId\":8,\"amount\":30}"))
                .andExpect(status().isOk());
        switch (action) {
            case "escrow-pay" -> verify(wallets).payOrderEscrow("A1", 7L, 8L, new BigDecimal("30"));
            case "escrow-settle" -> verify(wallets).settleOrderEscrow("A1");
            case "escrow-refund" -> verify(wallets).refundOrderEscrow("A1");
        }
    }
}
