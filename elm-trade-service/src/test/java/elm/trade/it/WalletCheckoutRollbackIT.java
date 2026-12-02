package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class WalletCheckoutRollbackIT extends TradeIntegrationTest {
    @Test
    void failedEscrowRollsBackInsertedOrderAndPreservesCart() throws Exception {
        shop.setMerchantId(90L);
        addDish(ALICE, DISH_A, 2);
        doThrow(new BusinessException("钱包可用余额不足")).when(wallets).payOrderEscrow(any());
        mvc.perform(
                        post("/api/v1/orders")
                                .with(as(ALICE))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"shopId\":11,\"addressId\":31,\"paymentMethod\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("钱包可用余额不足"));
        assertThat(orders.selectCount(null)).isZero();
        assertThat(details.selectCount(null)).isZero();
        assertThat(cartOf(ALICE)).hasSize(1);
    }
}
