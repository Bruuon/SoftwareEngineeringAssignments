package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.UserRole;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/**
 * Redis 不可达时，商家端订单列表缓存的读失败与失效失败都要计数，而不是只写日志。
 *
 * <p>这里故意指向不可达端口，所以不加本地 Redis 门控：其他缓存用例需要真实 Redis， 本用例需要的是“Redis 不存在”这一条件。
 */
@TestPropertySource(properties = {
    "elm.merchant-order-list-cache.enabled=true",
    "spring.redis.port=6399",
    "spring.redis.database=4"
})
class MerchantOrderListCacheFailureMetricsIT extends TradeIntegrationTest {

    private static final long MERCHANT = 5L;
    private static final String CACHE = "merchant-order-list";
    private static final String READ_FAILURES = "elm.cache.read.failures";
    private static final String INVALIDATION_FAILURES = "elm.cache.invalidation.failures";

    @Autowired private MeterRegistry meters;

    @Test
    void failedMerchantListReadIsCounted() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        double readFailures = counter(READ_FAILURES);

        mvc.perform(get("/api/v1/merchant/shops/{shopId}/orders", SHOP_A)
                        .with(as(MERCHANT, UserRole.MERCHANT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        assertThat(counter(READ_FAILURES) - readFailures)
                .as("Redis 不可达时商家列表缓存读失败应计数，查询仍返回数据库结果")
                .isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void failedMerchantListInvalidationIsCounted() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        long orderId = orders.selectList(null).get(0).getId();
        double invalidationFailures = counter(INVALIDATION_FAILURES);

        mvc.perform(post("/api/v1/orders/{id}/cancel", orderId).with(as(ALICE)))
                .andExpect(status().isOk());

        assertThat(counter(INVALIDATION_FAILURES) - invalidationFailures)
                .as("订单变化后商家列表缓存失效失败应计数")
                .isGreaterThanOrEqualTo(1.0);
    }

    private void create(long userId, long shopId, long dishId) throws Exception {
        addDish(userId, dishId, 1);
        order(userId, shopId).andExpect(status().isCreated());
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", CACHE).counter();
        return counter == null ? 0 : counter.count();
    }
}
