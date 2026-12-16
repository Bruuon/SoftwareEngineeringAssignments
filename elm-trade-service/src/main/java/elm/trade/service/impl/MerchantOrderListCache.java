package elm.trade.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageResult;
import elm.trade.dto.OrderQuery;
import elm.trade.vo.OrderVO;

import io.seata.core.context.RootContext;
import io.seata.tm.api.transaction.TransactionHookAdapter;
import io.seata.tm.api.transaction.TransactionHookManager;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

/**
 * 商家端订单列表的读缓存。
 *
 * <p>缓存以店铺为单位：版本键 {@code trade:merchant-order-list:v1:{shopId}} 在订单集合或排序变化后删除，
 * 数据键在版本键之后拼上页码、每页条数、状态与退款过滤，旧版本的键随 TTL 过期。
 *
 * <p>这里用 Redis 版本键而不是账户行上的数据库版本字段：店铺行属于店铺服务，交易库没有能与订单变更
 * 同事务递增的店铺行；订单变更本来就走交易服务的事务，失效跟着提交后回调即可。
 */
@Slf4j
@Component
public class MerchantOrderListCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 30 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
    private static final String PREFIX = "trade:merchant-order-list:v1:";
    private static final String LOADING = "loading:";
    /** 占位票寿命：只覆盖一次回源，持有者异常退出时最多锁住 key 这么久。 */
    private static final Duration LOADING_TTL = Duration.ofSeconds(2);
    private static final long WAIT_STEP_NANOS = Duration.ofMillis(20).toNanos();
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);
    private static final TypeReference<PageResult<OrderVO>> PAGE = new TypeReference<>() {};

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final OrderCacheMetrics metrics;
    private final boolean enabled;
    private final Random random;

    @Autowired
    public MerchantOrderListCache(StringRedisTemplate redis, ObjectMapper json, OrderCacheMetrics metrics,
            @Value("${elm.merchant-order-list-cache.enabled:true}") boolean enabled) {
        this(redis, json, metrics, enabled, new Random());
    }

    MerchantOrderListCache(StringRedisTemplate redis, ObjectMapper json, OrderCacheMetrics metrics,
            boolean enabled, Random random) {
        this.redis = redis;
        this.json = json;
        this.metrics = metrics;
        this.enabled = enabled;
        this.random = random;
    }

    PageResult<OrderVO> readList(Long shopId, OrderQuery query, Supplier<PageResult<OrderVO>> database) {
        if (!enabled || shopId == null) {
            return database.get();
        }

        query.normalize();
        String orderNo = query.getOrderNo() == null ? "" : query.getOrderNo().strip();
        if (orderNo.length() > 128) {
            return database.get();
        }

        String versionKey = versionKey(shopId);
        String cacheKey = null;
        String ticket = null;
        boolean owner = false;
        try {
            String version = redis.opsForValue().get(versionKey);
            if (version == null) {
                String candidate = UUID.randomUUID().toString();
                if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(versionKey, candidate, ttl()))) {
                    version = candidate;
                } else {
                    version = redis.opsForValue().get(versionKey);
                }
            }
            cacheKey = version == null ? null : versionKey + ":" + version + ":"
                    + query.getPage() + ":" + query.getPageSize() + ":" + query.getStatus() + ":"
                    + query.getRefundStatus() + ":" + orderNo;
            if (cacheKey != null) {
                long deadline = System.nanoTime() + LOADING_TTL.toNanos();
                String cached = redis.opsForValue().get(cacheKey);
                if (cached != null && !cached.startsWith(LOADING)) {
                    metrics.hit(OrderCacheMetrics.MERCHANT_ORDER_LIST);
                    return json.readValue(cached, PAGE);
                }
                if (cached != null) {
                    // 别的请求正持有占位票：等它填充，票过期还没值就自己回源。
                    cached = awaitFill(cacheKey, deadline);
                    if (cached != null) {
                        return json.readValue(cached, PAGE);
                    }
                }
                ticket = LOADING + UUID.randomUUID();
                owner = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(cacheKey, ticket, LOADING_TTL));
                if (!owner) {
                    cached = awaitFill(cacheKey, deadline);
                    if (cached != null) {
                        return json.readValue(cached, PAGE);
                    }
                }
            }
            metrics.miss(OrderCacheMetrics.MERCHANT_ORDER_LIST);
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Merchant order list cache read failed", unavailable);
            metrics.readFailure(OrderCacheMetrics.MERCHANT_ORDER_LIST);
            cacheKey = null;
        }

        PageResult<OrderVO> page;
        try {
            page = database.get();
        } catch (RuntimeException failure) {
            releaseQuietly(cacheKey, ticket, owner);
            throw failure;
        }
        if (cacheKey != null) {
            try {
                // 版本键被删除后旧键不可达，写入竞态最多留下一个 30 秒内过期的孤立键。
                redis.opsForValue().set(cacheKey, json.writeValueAsString(page), ttl());
            } catch (DataAccessException | JsonProcessingException unavailable) {
                log.debug("Merchant order list cache write failed", unavailable);
            }
        }
        return page;
    }

    /** 店铺订单集合或排序变化后删版本键：提交后执行，失败只计数，不影响业务结果。 */
    void invalidateAfterCommit(Long shopId) {
        if (!enabled || shopId == null) {
            return;
        }
        List<String> keys = List.of(versionKey(shopId));
        Runnable invalidate = () -> {
            try {
                redis.delete(keys);
            } catch (DataAccessException unavailable) {
                log.warn("Merchant order list cache invalidation failed for keys {}", keys, unavailable);
                metrics.invalidationFailure(OrderCacheMetrics.MERCHANT_ORDER_LIST);
            }
        };
        if (RootContext.inGlobalTransaction()) {
            TransactionHookManager.registerHook(new TransactionHookAdapter() {
                @Override
                public void afterCommit() {
                    invalidate.run();
                }

                @Override
                public void afterRollback() {
                    invalidate.run();
                }
            });
        } else if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidate.run();
                }
            });
        } else {
            invalidate.run();
        }
    }

    static String versionKey(Long shopId) {
        return PREFIX + shopId;
    }

    /** 占位票期间轮询等待：返回别人写好的值；票消失或过期返回 null，交给调用方自己回源。 */
    private String awaitFill(String key, long deadlineNanos) {
        while (System.nanoTime() < deadlineNanos) {
            String value = redis.opsForValue().get(key);
            if (value == null || !value.startsWith(LOADING)) {
                return value;
            }
            LockSupport.parkNanos(WAIT_STEP_NANOS);
        }
        return null;
    }

    /** 回源失败时立刻清掉自己的占位票，别让后续请求等到票过期；只删自己的那张。 */
    private void releaseQuietly(String key, String ticket, boolean owner) {
        if (!owner || key == null) {
            return;
        }
        try {
            redis.execute(RELEASE, List.of(key), ticket);
        } catch (DataAccessException unavailable) {
            log.debug("Merchant order list cache ticket release failed for key {}", key, unavailable);
        }
    }

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }
}
