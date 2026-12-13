package elm.trade.it;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.OrderStatus;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;

import java.util.List;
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

    @Autowired private StringRedisTemplate redis;

    @BeforeEach
    @AfterEach
    void clearListVersions() {
        redis.delete(List.of("trade:order-list:v1:" + ALICE, "trade:order-list:v1:" + BOB));
    }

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

    @Test
    void refundApplicationRefreshesFilteredList() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        long orderId = orders.selectList(null).get(0).getId();
        jdbc.update("UPDATE orders SET status = ?, payment_method = 2, paid_at = CURRENT_TIMESTAMP WHERE id = ?",
                OrderStatus.DISPATCHED, orderId);
        list(ALICE, "?refundStatus=MERCHANT_PENDING").andExpect(jsonPath("$.data.total").value(0));

        mvc.perform(post("/api/v1/orders/{id}/refund", orderId).with(as(ALICE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"NOT_RECEIVED","reason":"订单未送达"}
                                """))
                .andExpect(status().isCreated());

        list(ALICE, "?refundStatus=MERCHANT_PENDING").andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("MERCHANT_PENDING"));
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
