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
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/**
 * Redis 不可达时，退款列表缓存的读失败与失效失败都要计数，而不是只写日志。
 *
 * <p>这里故意指向不可达端口，所以不加本地 Redis 门控：其他缓存用例需要真实 Redis，本用例需要的是
 * “Redis 不存在”这一条件。
 */
@TestPropertySource(properties = {
    "elm.refund-list-cache.enabled=true",
    "spring.redis.port=6399",
    "spring.redis.database=5"
})
class RefundListCacheFailureMetricsIT extends TradeIntegrationTest {

    private static final long ADMIN = 16L;
    private static final long ORDER_ID = 101L;
    private static final String CACHE = "refund-list";
    private static final String READ_FAILURES = "elm.cache.read.failures";
    private static final String INVALIDATION_FAILURES = "elm.cache.invalidation.failures";

    @Autowired private MeterRegistry meters;

    @Test
    void failedQueueReadIsCounted() throws Exception {
        jdbc.update("""
                INSERT INTO orders (id, order_no, user_id, shop_id, status, amount, payable_amount,
                                    payment_method, paid_at, consignee, phone, region, address_detail)
                VALUES (?, 'REFUND-101', ?, ?, 3, 25.00, 25.00, 2, '2020-01-01 10:00:00',
                        '顾客', '13800000001', '区域', '地址')
                """, ORDER_ID, ALICE, SHOP_A);
        jdbc.update("""
                INSERT INTO order_refunds (order_id, status, category, customer_reason, applied_at,
                                           merchant_due_at, platform_received_at)
                VALUES (?, 'PLATFORM_PENDING', 'NOT_RECEIVED', '送餐超时且未收到餐品',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, ORDER_ID);
        double readFailures = counter(READ_FAILURES);

        mvc.perform(get("/api/v1/admin/refunds")
                        .param("pending", "true")
                        .with(as(ADMIN, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        assertThat(counter(READ_FAILURES) - readFailures)
                .as("Redis 不可达时退款列表缓存读失败应计数，查询仍返回数据库结果")
                .isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void failedQueueInvalidationIsCounted() throws Exception {
        jdbc.update("""
                INSERT INTO orders (id, order_no, user_id, shop_id, status, amount, payable_amount,
                                    payment_method, paid_at, consignee, phone, region, address_detail)
                VALUES (?, 'REFUND-101', ?, ?, 3, 25.00, 25.00, 2, '2020-01-01 10:00:00',
                        '顾客', '13800000001', '区域', '地址')
                """, ORDER_ID, ALICE, SHOP_A);
        double invalidationFailures = counter(INVALIDATION_FAILURES);

        mvc.perform(post("/api/v1/orders/{id}/refund", ORDER_ID)
                        .with(as(ALICE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"NOT_RECEIVED","reason":"送餐超时且未收到餐品"}
                                """))
                .andExpect(status().isCreated());

        assertThat(counter(INVALIDATION_FAILURES) - invalidationFailures)
                .as("退款申请后退款列表缓存失效失败应计数")
                .isGreaterThanOrEqualTo(1.0);
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", CACHE).counter();
        return counter == null ? 0 : counter.count();
    }
}
