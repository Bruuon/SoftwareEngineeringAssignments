package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.UserRole;
import elm.trade.service.impl.RefundService;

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

import javax.annotation.Resource;

/**
 * 平台端退款/售后队列（{@code GET /api/v1/admin/refunds}）的读缓存。
 *
 * <p>退款列表目前只有平台侧入口；顾客与商家侧只有退款详情，没有列表接口，售后筛选挂在各自的订单列表上
 * （{@code refundStatus} 过滤），由订单列表缓存负责，不在本用例范围。
 *
 * <p>缓存键要区分状态过滤（pending）、订单号、店铺过滤、页码与每页条数；退款生命周期的每一步
 * （申请、撤回、申诉、商家裁决、平台裁决、超时升级）都可能改变该队列，读路径必须回源。
 */
@EnabledIf(
        value = "localRedisAvailable",
        disabledReason = "未检测到本地 Redis（默认 127.0.0.1:6379），跳过退款列表缓存集成测试")
@TestPropertySource(properties = {
    "elm.refund-list-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT:6379}",
    // 独立逻辑库：订单列表/详情（默认库）与商家订单列表（4 号库）用例各自清键，避免互相干扰。
    "spring.redis.database=5",
    // 生产默认 150ms 超时太贴近本地首次建连的抖动，用例夹具清键时容易假失败。
    "spring.redis.connect-timeout=3s",
    "spring.redis.timeout=3s"
})
class RefundListCacheIT extends TradeIntegrationTest {

    private static final long MERCHANT = 15L;
    private static final long ADMIN = 16L;
    private static final long PLATFORM_ORDER = 101L;
    private static final long REVIEWED_ORDER = 102L;
    private static final String CACHE = "refund-list";
    private static final String HITS = "elm.cache.hits";
    private static final String MISSES = "elm.cache.misses";
    private static final String KEY_PREFIX = "trade:refund-list:v1:";

    @Autowired private StringRedisTemplate redis;
    @Autowired private MeterRegistry meters;
    @Resource private RefundService refunds;

    @BeforeEach
    @AfterEach
    void clearRefundListCache() {
        var keys = redis.keys(KEY_PREFIX + "*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    @Test
    void repeatedPlatformQueueReadUsesCachedPage() throws Exception {
        seedPlatformPending(PLATFORM_ORDER, "REFUND-101", SHOP_A);
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(1));

        // 直接改库，让“命中缓存”和“重新查库”给出不同结果。
        jdbc.update("UPDATE order_refunds SET status = 'REFUNDED', platform_approved = TRUE,"
                + " platform_reviewed_at = CURRENT_TIMESTAMP WHERE order_id = ?", PLATFORM_ORDER);

        queue("?pending=true")
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("PLATFORM_PENDING"));
    }

    @Test
    void cachedReadsCountHitsAndMisses() throws Exception {
        seedPlatformPending(PLATFORM_ORDER, "REFUND-101", SHOP_A);
        double hitsBefore = counter(HITS);
        double missesBefore = counter(MISSES);

        queue("?pending=true");
        queue("?pending=true");

        assertThat(counter(HITS) - hitsBefore).as("相同的第二次平台退款列表查询应命中缓存").isEqualTo(1.0);
        assertThat(counter(MISSES) - missesBefore).as("第一次平台退款列表查询应未命中缓存").isEqualTo(1.0);
    }

    @Test
    void pendingOrderNoShopPageAndPageSizeDoNotShareEntries() throws Exception {
        seedPlatformPending(PLATFORM_ORDER, "REFUND-101", SHOP_A);
        seedReviewed(REVIEWED_ORDER, "REFUND-102", SHOP_B);

        double hitsBefore = counter(HITS);
        double missesBefore = counter(MISSES);

        queue("?pending=true").andExpect(jsonPath("$.data.total").value(1));
        queue("?pending=false")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("REFUNDED"));
        queue("?pending=true&shopId=" + SHOP_B).andExpect(jsonPath("$.data.total").value(0));
        queue("?pending=true&shopId=" + SHOP_A).andExpect(jsonPath("$.data.total").value(1));
        queue("?orderNo=REFUND-102")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].orderNo").value("REFUND-102"));
        queue("?pending=true&page=2&pageSize=1")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records.length()").value(0));
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(1));

        assertThat(counter(MISSES) - missesBefore)
                .as("状态过滤、订单号、店铺过滤、页码与每页条数任一不同的查询应各自未命中")
                .isEqualTo(6.0);
        assertThat(counter(HITS) - hitsBefore).as("重复的相同查询应命中各自的缓存项").isEqualTo(1.0);
    }

    @Test
    void applicationAndWithdrawalRefreshPlatformQueue() throws Exception {
        seedOrder(PLATFORM_ORDER, "REFUND-101", SHOP_A);

        double missesBefore = counter(MISSES);
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(MISSES) - missesBefore).as("首次查询应未命中").isEqualTo(1.0);

        apply().andExpect(status().isCreated());
        missesBefore = counter(MISSES);
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(MISSES) - missesBefore)
                .as("申请退款会写入退款记录，之前读过的平台队列应失效")
                .isEqualTo(1.0);

        mvc.perform(post("/api/v1/orders/{id}/refund/withdraw", PLATFORM_ORDER).with(as(ALICE)))
                .andExpect(status().isOk());
        missesBefore = counter(MISSES);
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(MISSES) - missesBefore)
                .as("撤回退款会改变退款状态，平台队列应失效")
                .isEqualTo(1.0);
    }

    @Test
    void merchantReviewAppealAndPlatformReviewRefreshPlatformQueue() throws Exception {
        seedOrder(PLATFORM_ORDER, "REFUND-101", SHOP_A);
        apply().andExpect(status().isCreated());

        mvc.perform(post("/api/v1/merchant/orders/{id}/refund/review", PLATFORM_ORDER)
                        .with(as(MERCHANT, UserRole.MERCHANT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decision(false)))
                .andExpect(status().isOk());
        double missesBefore = counter(MISSES);
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(MISSES) - missesBefore)
                .as("商家裁决会改变退款状态，平台队列应失效")
                .isEqualTo(1.0);

        mvc.perform(post("/api/v1/orders/{id}/refund/appeal", PLATFORM_ORDER)
                        .with(as(ALICE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"实际未收到餐品\"}"))
                .andExpect(status().isOk());
        missesBefore = counter(MISSES);
        queue("?pending=true")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("PLATFORM_PENDING"));
        assertThat(counter(MISSES) - missesBefore)
                .as("申诉会把退款送进平台待处理队列，之前读过的空列表应失效")
                .isEqualTo(1.0);

        missesBefore = counter(MISSES);
        queue("?pending=false").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(MISSES) - missesBefore).as("已处理队列首次查询应未命中").isEqualTo(1.0);

        mvc.perform(post("/api/v1/admin/refunds/{id}/review", PLATFORM_ORDER)
                        .with(as(ADMIN, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decision(true)))
                .andExpect(status().isOk());
        missesBefore = counter(MISSES);
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(0));
        queue("?pending=false")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("REFUNDED"));
        assertThat(counter(MISSES) - missesBefore)
                .as("平台裁决会同时改变待处理与已处理两个队列，两条列表都应回源")
                .isEqualTo(2.0);
    }

    @Test
    void timeoutEscalationRefreshesPlatformQueue() throws Exception {
        seedOrder(PLATFORM_ORDER, "REFUND-101", SHOP_A);
        apply().andExpect(status().isCreated());
        jdbc.update("UPDATE order_refunds SET merchant_due_at = '2020-01-01 10:00:00' WHERE order_id = ?",
                PLATFORM_ORDER);

        double missesBefore = counter(MISSES);
        queue("?pending=true").andExpect(jsonPath("$.data.total").value(0));
        assertThat(counter(MISSES) - missesBefore).as("首次查询应未命中").isEqualTo(1.0);

        refunds.escalateExpired();

        missesBefore = counter(MISSES);
        queue("?pending=true")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("PLATFORM_PENDING"));
        assertThat(counter(MISSES) - missesBefore)
                .as("超时升级会把退款转入平台待处理，之前读过的空列表应失效")
                .isEqualTo(1.0);
    }

    @Test
    void cacheEntriesAreScopedToThePlatformQueueAndExpireQuickly() throws Exception {
        seedPlatformPending(PLATFORM_ORDER, "REFUND-101", SHOP_A);
        seedReviewed(REVIEWED_ORDER, "REFUND-102", SHOP_B);

        queue("?pending=true").andExpect(status().isOk());
        queue("?pending=false").andExpect(status().isOk());

        var keys = redis.keys(KEY_PREFIX + "*");
        assertThat(keys).as("平台退款列表缓存键应以退款列表前缀命名").isNotEmpty();
        assertThat(keys).allSatisfy(key -> assertThat(redis.getExpire(key)).isBetween(1L, 30L));
    }

    private ResultActions queue(String query) throws Exception {
        return mvc.perform(get("/api/v1/admin/refunds" + query).with(as(ADMIN, UserRole.ADMIN)))
                .andExpect(status().isOk());
    }

    private ResultActions apply() throws Exception {
        return mvc.perform(post("/api/v1/orders/{id}/refund", PLATFORM_ORDER)
                .with(as(ALICE))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"category":"NOT_RECEIVED","reason":"送餐超时且未收到餐品"}
                        """));
    }

    private static String decision(boolean approved) {
        return "{\"approved\":" + approved + ",\"reason\":\"经核对订单后作出决定\"}";
    }

    private void seedOrder(long orderId, String orderNo, long shopId) {
        jdbc.update("""
                INSERT INTO orders (id, order_no, user_id, shop_id, status, amount, payable_amount,
                                    payment_method, paid_at, consignee, phone, region, address_detail)
                VALUES (?, ?, ?, ?, 3, 25.00, 25.00, 2, '2020-01-01 10:00:00',
                        '顾客', '13800000001', '区域', '地址')
                """, orderId, orderNo, ALICE, shopId);
    }

    private void seedPlatformPending(long orderId, String orderNo, long shopId) {
        seedOrder(orderId, orderNo, shopId);
        jdbc.update("""
                INSERT INTO order_refunds (order_id, status, category, customer_reason, applied_at,
                                           merchant_due_at, platform_received_at)
                VALUES (?, 'PLATFORM_PENDING', 'NOT_RECEIVED', '送餐超时且未收到餐品',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, orderId);
    }

    private void seedReviewed(long orderId, String orderNo, long shopId) {
        seedOrder(orderId, orderNo, shopId);
        jdbc.update("""
                INSERT INTO order_refunds (order_id, status, category, customer_reason, applied_at,
                                           merchant_due_at, platform_received_at, platform_approved,
                                           platform_reviewed_at, refunded_at)
                VALUES (?, 'REFUNDED', 'NOT_RECEIVED', '送餐超时且未收到餐品',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, TRUE,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, orderId);
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", CACHE).counter();
        return counter == null ? 0 : counter.count();
    }
}
