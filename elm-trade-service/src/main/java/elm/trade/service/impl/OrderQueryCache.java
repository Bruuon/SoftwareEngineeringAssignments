package elm.trade.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;

import elm.common.PageResult;
import elm.trade.dto.OrderQuery;
import elm.trade.vo.OrderVO;

import elm.trade.vo.OrderDetailVO;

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

import static elm.trade.service.impl.OrderCacheMetrics.ORDER_DETAIL;
import static elm.trade.service.impl.OrderCacheMetrics.ORDER_LIST;

@Slf4j
@Component
public class OrderQueryCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 30 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
    private static final String LOADING = "loading:";
    /** 占位票寿命：只覆盖一次回源，持有者异常退出时最多锁住 key 这么久。 */
    private static final Duration LOADING_TTL = Duration.ofSeconds(2);
    private static final long WAIT_STEP_NANOS = Duration.ofMillis(20).toNanos();
    private static final DefaultRedisScript<Long> STORE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3]) and 1
            end
            return 0
            """, Long.class);
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final OrderCacheMetrics metrics;
    private final boolean detailEnabled;
    private final boolean listEnabled;
    private final Random random;

    private static final TypeReference<PageResult<OrderVO>> ORDER_PAGE = new TypeReference<>() {};

    @Autowired
    public OrderQueryCache(StringRedisTemplate redis, ObjectMapper json, OrderCacheMetrics metrics,
            @Value("${elm.order-detail-cache.enabled:true}") boolean detailEnabled,
            @Value("${elm.order-list-cache.enabled:true}") boolean listEnabled) {
        this(redis, json, metrics, detailEnabled, listEnabled, new Random());
    }

    OrderQueryCache(StringRedisTemplate redis, ObjectMapper json, OrderCacheMetrics metrics,
            boolean detailEnabled, boolean listEnabled, Random random) {
        this.redis = redis;
        this.json = json;
        this.metrics = metrics;
        this.detailEnabled = detailEnabled;
        this.listEnabled = listEnabled;
        this.random = random;
    }

    OrderDetailVO read(Long userId, Long orderId, Supplier<OrderDetailVO> database) {
        if (!detailEnabled || userId == null) {
            return database.get();
        }
        String key = key(userId, orderId);
        String ticket = LOADING + UUID.randomUUID();
        Duration ttl = ttl();
        boolean canStore;
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null && !cached.startsWith(LOADING)) {
                metrics.hit(ORDER_DETAIL);
                return json.readValue(cached, OrderDetailVO.class);
            }
            metrics.miss(ORDER_DETAIL);
            canStore = cached == null && Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, ticket, ttl));
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Order detail cache read failed", unavailable);
            metrics.readFailure(ORDER_DETAIL);
            return database.get();
        }
        OrderDetailVO detail = database.get();
        if (canStore) {
            try {
                // A concurrent commit can delete this ticket while the database read is in flight.
                redis.execute(STORE, List.of(key), ticket, json.writeValueAsString(detail),
                        Long.toString(ttl.toSeconds()));
            } catch (DataAccessException | JsonProcessingException unavailable) {
                log.debug("Order detail cache write failed", unavailable);
            }
        }
        return detail;
    }

    PageResult<OrderVO> readList(Long userId, OrderQuery query, Supplier<PageResult<OrderVO>> database) {
        if (!listEnabled || userId == null) {
            return database.get();
        }

        query.normalize();
        String orderNo = query.getOrderNo() == null ? "" : query.getOrderNo().strip();
        if (orderNo.length() > 128) {
            return database.get();
        }

        String versionKey = listVersionKey(userId);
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
                    + query.getShopId() + ":" + query.getRefundStatus() + ":" + orderNo;
            if (cacheKey != null) {
                long deadline = System.nanoTime() + LOADING_TTL.toNanos();
                String cached = redis.opsForValue().get(cacheKey);
                if (cached != null && !cached.startsWith(LOADING)) {
                    metrics.hit(ORDER_LIST);
                    return json.readValue(cached, ORDER_PAGE);
                }
                if (cached != null) {
                    // 别的请求正持有占位票：等它填充，票过期还没值就自己回源。
                    cached = awaitFill(cacheKey, deadline);
                    if (cached != null) {
                        return json.readValue(cached, ORDER_PAGE);
                    }
                }
                ticket = LOADING + UUID.randomUUID();
                owner = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(cacheKey, ticket, LOADING_TTL));
                if (!owner) {
                    cached = awaitFill(cacheKey, deadline);
                    if (cached != null) {
                        return json.readValue(cached, ORDER_PAGE);
                    }
                }
            }
            metrics.miss(ORDER_LIST);
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Order list cache read failed", unavailable);
            metrics.readFailure(ORDER_LIST);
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
                // An in-flight fill may write to an old version, which subsequent requests cannot reach.
                redis.opsForValue().set(cacheKey, json.writeValueAsString(page), ttl());
            } catch (DataAccessException | JsonProcessingException unavailable) {
                log.debug("Order list cache write failed", unavailable);
            }
        }
        return page;
    }

    void invalidateAfterCommit(Long userId, Long orderId) {
        if (detailEnabled && listEnabled) {
            invalidateAfterCommit(List.of(key(userId, orderId), listVersionKey(userId)),
                    ORDER_DETAIL, ORDER_LIST);
        } else if (detailEnabled) {
            invalidateAfterCommit(List.of(key(userId, orderId)), ORDER_DETAIL);
        } else {
            invalidateListAfterCommit(userId);
        }
    }

    void invalidateListAfterCommit(Long userId) {
        if (listEnabled) {
            invalidateAfterCommit(List.of(listVersionKey(userId)), ORDER_LIST);
        }
    }

    private void invalidateAfterCommit(List<String> keys, String... caches) {
        Runnable invalidate = () -> {
            try {
                redis.delete(keys);
            } catch (DataAccessException unavailable) {
                log.warn("Order cache invalidation failed for keys {}", keys, unavailable);
                for (String cache : caches) {
                    metrics.invalidationFailure(cache);
                }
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

    static String listVersionKey(Long userId) {
        return "trade:order-list:v1:" + userId;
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
            log.debug("Order list cache ticket release failed for key {}", key, unavailable);
        }
    }

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }

    private static String key(Long userId, Long orderId) {
        return "trade:order-detail:v1:" + userId + ":" + orderId;
    }
}
