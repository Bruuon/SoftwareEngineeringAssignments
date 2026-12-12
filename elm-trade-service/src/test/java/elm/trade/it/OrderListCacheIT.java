package elm.trade.it;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.OrderStatus;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

@EnabledIfEnvironmentVariable(named = "ORDER_CACHE_TEST_REDIS_PORT", matches = "[0-9]+")
@TestPropertySource(properties = {
    "elm.order-detail-cache.enabled=true",
    "elm.order-list-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT}"
})
class OrderListCacheIT extends TradeIntegrationTest {

    @Test
    void identicalRequestUsesCachedList() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        list(ALICE, "").andExpect(jsonPath("$.data.records[0].status").value(OrderStatus.PENDING_DISPATCH));

        // Out-of-band database change lets the test distinguish a cache hit from a new read.
        jdbc.update("UPDATE orders SET status = ? WHERE user_id = ?", OrderStatus.DISPATCHED, ALICE);

        list(ALICE, "").andExpect(jsonPath("$.data.records[0].status").value(OrderStatus.PENDING_DISPATCH));
    }

    @Test
    void customerPaginationAndFiltersDoNotShareCacheEntries() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        create(ALICE, SHOP_B, DISH_B);

        list(ALICE, "").andExpect(jsonPath("$.data.total").value(2));
        list(BOB, "").andExpect(jsonPath("$.data.total").value(0));
        list(ALICE, "?shopId=" + SHOP_A).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].shopId").value(SHOP_A));
        list(ALICE, "?status=" + OrderStatus.CANCELLED).andExpect(jsonPath("$.data.total").value(0));
        list(ALICE, "?page=2&pageSize=1").andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].shopId").value(SHOP_A));
    }

    @Test
    void creationAndCancellationRefreshPreviouslyQueriedLists() throws Exception {
        list(ALICE, "").andExpect(jsonPath("$.data.total").value(0));
        create(ALICE, SHOP_A, DISH_A);
        long orderId = orders.selectList(null).get(0).getId();
        list(ALICE, "").andExpect(jsonPath("$.data.total").value(1));
        list(ALICE, "?status=" + OrderStatus.CANCELLED).andExpect(jsonPath("$.data.total").value(0));

        mvc.perform(post("/api/v1/orders/{id}/cancel", orderId).with(as(ALICE)))
                .andExpect(status().isOk());

        list(ALICE, "").andExpect(jsonPath("$.data.records[0].status").value(OrderStatus.CANCELLED));
        list(ALICE, "?status=" + OrderStatus.CANCELLED).andExpect(jsonPath("$.data.total").value(1));
    }

    private void create(long userId, long shopId, long dishId) throws Exception {
        addDish(userId, dishId, 1);
        order(userId, shopId).andExpect(status().isCreated());
    }

    private ResultActions list(long userId, String query) throws Exception {
        return mvc.perform(get("/api/v1/orders" + query).with(as(userId)))
                .andExpect(status().isOk());
    }
}
