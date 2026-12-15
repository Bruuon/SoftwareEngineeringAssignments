package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.OrderStatus;
import elm.common.UserRole;
import elm.trade.entity.Order;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 商家端订单列表读缓存。
 *
 * <p>缓存按店铺维度，键还要区分状态过滤、页码与每页条数；新订单、状态变更（派送/完成）、 顾客取消与退款申请都会改变该店铺的订单集合或排序，读路径必须回源。
 */
@EnabledIf(
        value = "localRedisAvailable",
        disabledReason = "未检测到本地 Redis（默认 127.0.0.1:6379），跳过商家订单列表缓存集成测试")
@TestPropertySource(properties = {
    "elm.merchant-order-list-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT:6379}",
    // 独立逻辑库：顾客订单列表/详情用例使用默认库，避免互相清键。
    "spring.redis.database=4",
    // 生产默认 150ms 超时太贴近本地首次建连的抖动，用例夹具清键时容易假失败。
    "spring.redis.connect-timeout=3s",
    "spring.redis.timeout=3s"
})
class MerchantOrderListCacheIT extends TradeIntegrationTest {

    private static final long MERCHANT = 5L;
    private static final String CACHE = "merchant-order-list";
    private static final String HITS = "elm.cache.hits";
    private static final String MISSES = "elm.cache.misses";
    private static final String KEY_PREFIX = "trade:merchant-order-list:v1:";

    @Autowired private StringRedisTemplate redis;
    @Autowired private MeterRegistry meters;

    @BeforeEach
    @AfterEach
    void clearMerchantListCache() {
        var keys = redis.keys(KEY_PREFIX + "*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    @Test
    void repeatReadUsesCachedPage() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        list(SHOP_A, "").andExpect(jsonPath("$.data.records[0].status").value(OrderStatus.PENDING_DISPATCH));

        // 直接改库，让“命中缓存”和“重新查库”给出不同结果。
        jdbc.update("UPDATE orders SET status = ? WHERE shop_id = ?", OrderStatus.DISPATCHED, SHOP_A);

        list(SHOP_A, "").andExpect(jsonPath("$.data.records[0].status").value(OrderStatus.PENDING_DISPATCH));
    }

    @Test
    void cachedReadsCountHitsAndMisses() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        double hitsBefore = counter(HITS);
        double missesBefore = counter(MISSES);

        list(SHOP_A, "");
        list(SHOP_A, "");

        assertThat(counter(HITS) - hitsBefore).as("相同的第二次商家列表查询应命中缓存").isEqualTo(1.0);
        assertThat(counter(MISSES) - missesBefore).as("第一次商家列表查询应未命中缓存").isEqualTo(1.0);
    }

    @Test
    void shopStatusPageAndPageSizeDoNotShareEntries() throws Exception {
        long pending = create(ALICE, SHOP_A, DISH_A);
        long cancelled = create(ALICE, SHOP_A, DISH_A2);
        mvc.perform(post("/api/v1/orders/{id}/cancel", cancelled).with(as(ALICE)))
                .andExpect(status().isOk());

        double hitsBefore = counter(HITS);
        double missesBefore = counter(MISSES);

        list(SHOP_A, "").andExpect(jsonPath("$.data.total").value(2));
        list(SHOP_A, "?status=" + OrderStatus.PENDING_DISPATCH)
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(pending));
        list(SHOP_A, "?status=" + OrderStatus.CANCELLED)
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(cancelled));
        list(SHOP_A, "?status=" + OrderStatus.PENDING_DISPATCH + "&page=2&pageSize=1")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records.length()").value(0));
        list(SHOP_B, "").andExpect(jsonPath("$.data.total").value(0));
        list(SHOP_A, "").andExpect(jsonPath("$.data.total").value(2));
        list(SHOP_A, "?status=" + OrderStatus.PENDING_DISPATCH).andExpect(jsonPath("$.data.total").value(1));

        assertThat(counter(MISSES) - missesBefore)
                .as("店铺、状态、页码与每页条数任一不同的查询应各自未命中")
                .isEqualTo(5.0);
        assertThat(counter(HITS) - hitsBefore).as("重复的相同查询应命中各自的缓存项").isEqualTo(2.0);
    }

    @Test
    void newOrderRefreshesPreviouslyReadPage() throws Exception {
        double hitsBefore = counter(HITS);
        list(SHOP_A, "").andExpect(jsonPath("$.data.total").value(0));
        list(SHOP_A, "").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(HITS) - hitsBefore).as("重复查询应命中缓存").isEqualTo(1.0);

        double missesBefore = counter(MISSES);
        create(ALICE, SHOP_A, DISH_A);

        list(SHOP_A, "").andExpect(jsonPath("$.data.total").value(1));
        assertThat(counter(MISSES) - missesBefore)
                .as("新订单创建会改变店铺订单集合，之前读过的列表应失效并回源")
                .isEqualTo(1.0);
    }

    @Test
    void merchantStatusChangesRefreshStatusFilteredPages() throws Exception {
        long orderId = create(ALICE, SHOP_A, DISH_A);
        double hitsBefore = counter(HITS);
        double missesBefore = counter(MISSES);

        list(SHOP_A, "?status=" + OrderStatus.DISPATCHED).andExpect(jsonPath("$.data.total").value(0));
        list(SHOP_A, "?status=" + OrderStatus.DISPATCHED).andExpect(jsonPath("$.data.total").value(0));

        mvc.perform(post("/api/v1/merchant/orders/{id}/dispatch", orderId).with(as(MERCHANT, UserRole.MERCHANT)))
                .andExpect(status().isOk());

        list(SHOP_A, "?status=" + OrderStatus.DISPATCHED).andExpect(jsonPath("$.data.total").value(1));
        list(SHOP_A, "?status=" + OrderStatus.PENDING_DISPATCH).andExpect(jsonPath("$.data.total").value(0));

        mvc.perform(post("/api/v1/merchant/orders/{id}/complete", orderId).with(as(MERCHANT, UserRole.MERCHANT)))
                .andExpect(status().isOk());

        list(SHOP_A, "?status=" + OrderStatus.COMPLETED).andExpect(jsonPath("$.data.total").value(1));

        assertThat(counter(HITS) - hitsBefore).as("派送前的重复查询应命中缓存").isEqualTo(1.0);
        assertThat(counter(MISSES) - missesBefore).as("派送与完成都会让状态过滤的列表回源").isEqualTo(4.0);
    }

    @Test
    void refundApplicationRefreshesFilteredPage() throws Exception {
        long orderId = create(ALICE, SHOP_A, DISH_A);
        jdbc.update("UPDATE orders SET status = ?, payment_method = 2, paid_at = CURRENT_TIMESTAMP WHERE id = ?",
                OrderStatus.DISPATCHED, orderId);

        double hitsBefore = counter(HITS);
        list(SHOP_A, "?refundStatus=MERCHANT_PENDING").andExpect(jsonPath("$.data.total").value(0));
        list(SHOP_A, "?refundStatus=MERCHANT_PENDING").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(HITS) - hitsBefore).as("重复查询应命中缓存").isEqualTo(1.0);

        double missesBefore = counter(MISSES);
        mvc.perform(post("/api/v1/orders/{id}/refund", orderId).with(as(ALICE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"NOT_RECEIVED","reason":"订单未送达"}
                                """))
                .andExpect(status().isCreated());

        list(SHOP_A, "?refundStatus=MERCHANT_PENDING")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("MERCHANT_PENDING"));
        assertThat(counter(MISSES) - missesBefore)
                .as("退款申请会改变店铺订单的退款过滤结果，列表应回源")
                .isEqualTo(1.0);
    }

    @Test
    void cacheEntriesAreScopedToTheShopAndExpireQuickly() throws Exception {
        create(ALICE, SHOP_A, DISH_A);
        list(SHOP_A, "");
        list(SHOP_B, "");

        var shopAKeys = redis.keys(KEY_PREFIX + SHOP_A + "*");
        assertThat(shopAKeys).as("商家列表缓存键按店铺维度命名").isNotEmpty();
        assertThat(shopAKeys).allSatisfy(key -> assertThat(redis.getExpire(key)).isBetween(1L, 30L));
        assertThat(redis.keys(KEY_PREFIX + SHOP_B + "*")).as("店铺 B 的查询不应写进店铺 A 的缓存键").isNotEmpty();
    }

    private long create(long userId, long shopId, long dishId) throws Exception {
        addDish(userId, dishId, 1);
        order(userId, shopId).andExpect(status().isCreated());
        return orders.selectList(null).stream().mapToLong(Order::getId).max().orElseThrow();
    }

    private ResultActions list(long shopId, String query) throws Exception {
        return mvc.perform(get("/api/v1/merchant/shops/{shopId}/orders" + query, shopId)
                        .with(as(MERCHANT, UserRole.MERCHANT)))
                .andExpect(status().isOk());
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", CACHE).counter();
        return counter == null ? 0 : counter.count();
    }
}
