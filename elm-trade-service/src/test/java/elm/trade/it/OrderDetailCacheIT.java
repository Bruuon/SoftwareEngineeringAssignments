package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.OrderStatus;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

@EnabledIf(
        value = "localRedisAvailable",
        disabledReason = "未检测到本地 Redis（默认 127.0.0.1:6379），跳过订单详情缓存集成测试")
@TestPropertySource(properties = {
    "elm.order-detail-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT:6379}"
})
class OrderDetailCacheIT extends TradeIntegrationTest {

    @Autowired private StringRedisTemplate redis;
    @Autowired private MeterRegistry meters;

    private long orderId;

    @AfterEach
    void removeTestCacheEntry() {
        redis.delete("trade:order-detail:v1:" + ALICE + ":" + orderId);
        redis.delete("trade:order-detail:v1:" + BOB + ":" + orderId);
    }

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
        assertThat(redis.getExpire("trade:order-detail:v1:" + ALICE + ":" + orderId))
                .isBetween(1L, 30L);
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", OrderStatus.DISPATCHED, orderId);
        detail(ALICE).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(OrderStatus.PENDING_DISPATCH));

    }

    @Test
    void cachedReadsCountHitsAndMisses() throws Exception {
        double hitsBefore = counter("elm.cache.hits", "order-detail");
        double missesBefore = counter("elm.cache.misses", "order-detail");

        detail(ALICE).andExpect(status().isOk());
        detail(ALICE).andExpect(status().isOk());

        assertThat(counter("elm.cache.hits", "order-detail") - hitsBefore)
                .as("相同的第二次详情读取应命中缓存")
                .isEqualTo(1.0);
        assertThat(counter("elm.cache.misses", "order-detail") - missesBefore)
                .as("第一次详情读取应未命中缓存")
                .isEqualTo(1.0);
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

    private double counter(String name, String cache) {
        Counter counter = meters.find(name).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }
}
