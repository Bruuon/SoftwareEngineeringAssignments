package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** Redis 不可达时，缓存读失败和失效失败都要计数，而不是只写日志。 */
@TestPropertySource(properties = {
    "elm.order-detail-cache.enabled=true",
    "elm.order-list-cache.enabled=true",
    "spring.redis.port=6399"
})
class OrderCacheFailureMetricsIT extends TradeIntegrationTest {

    @Autowired private MeterRegistry meters;

    @Test
    void failedListAndDetailReadsAreCounted() throws Exception {
        addDish(ALICE, DISH_A, 1);
        order(ALICE, SHOP_A).andExpect(status().isCreated());
        long orderId = orders.selectList(null).get(0).getId();

        double listReadFailures = counter("elm.cache.read.failures", "order-list");
        double detailReadFailures = counter("elm.cache.read.failures", "order-detail");

        mvc.perform(get("/api/v1/orders").with(as(ALICE))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/orders/{id}", orderId).with(as(ALICE))).andExpect(status().isOk());

        assertThat(counter("elm.cache.read.failures", "order-list") - listReadFailures)
                .as("订单列表缓存读失败应计数")
                .isGreaterThanOrEqualTo(1.0);
        assertThat(counter("elm.cache.read.failures", "order-detail") - detailReadFailures)
                .as("订单详情缓存读失败应计数")
                .isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void failedInvalidationsAreCounted() throws Exception {
        addDish(ALICE, DISH_A, 1);
        order(ALICE, SHOP_A).andExpect(status().isCreated());
        long orderId = orders.selectList(null).get(0).getId();
        double invalidationFailures = total("elm.cache.invalidation.failures");

        mvc.perform(post("/api/v1/orders/{id}/cancel", orderId).with(as(ALICE)))
                .andExpect(status().isOk());

        assertThat(total("elm.cache.invalidation.failures") - invalidationFailures)
                .as("订单缓存失效失败应计数")
                .isGreaterThanOrEqualTo(1.0);
    }

    private double counter(String name, String cache) {
        Counter counter = meters.find(name).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }

    private double total(String name) {
        return meters.getMeters().stream()
                .filter(meter -> name.equals(meter.getId().getName()))
                .filter(Counter.class::isInstance)
                .map(Counter.class::cast)
                .mapToDouble(Counter::count)
                .sum();
    }
}
