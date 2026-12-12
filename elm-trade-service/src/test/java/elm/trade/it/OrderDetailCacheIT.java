package elm.trade.it;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.OrderStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class OrderDetailCacheIT extends TradeIntegrationTest {


    private long orderId;

    @BeforeEach
    void createOrder() throws Exception {
        addDish(ALICE, DISH_A, 1);
        order(ALICE, SHOP_A).andExpect(status().isCreated());
        orderId = orders.selectList(null).get(0).getId();
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", OrderStatus.PENDING_DISPATCH, orderId);
    }

    @Test
    void repeatReadUsesCacheWithoutQueryingTheOrderAgain() throws Exception {
        detail(ALICE).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(OrderStatus.PENDING_DISPATCH));
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", OrderStatus.DISPATCHED, orderId);
        detail(ALICE).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(OrderStatus.PENDING_DISPATCH));

    }

    @Test
    void cachedOrderCannotBeReadByAnotherCustomer() throws Exception {
        detail(ALICE).andExpect(status().isOk());
        detail(BOB).andExpect(status().isForbidden());
    }

    @Test
    void successfulCancellationInvalidatesCachedDetail() throws Exception {
        detail(ALICE).andExpect(jsonPath("$.data.status").value(OrderStatus.PENDING_DISPATCH));
        mvc.perform(post("/api/v1/orders/{id}/cancel", orderId).with(as(ALICE)))
                .andExpect(status().isOk());
        detail(ALICE).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(OrderStatus.CANCELLED));
        detail(ALICE).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(OrderStatus.CANCELLED));
    }

    private ResultActions detail(long userId) throws Exception {
        return mvc.perform(get("/api/v1/orders/{id}", orderId).with(as(userId)));
    }
}
