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
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.UUID;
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
        String cacheKey;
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
                String cached = redis.opsForValue().get(cacheKey);
                if (cached != null) {
                    metrics.hit(OrderCacheMetrics.MERCHANT_ORDER_LIST);
                    return json.readValue(cached, PAGE);
                }
            }
            metrics.miss(OrderCacheMetrics.MERCHANT_ORDER_LIST);
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Merchant order list cache read failed", unavailable);
            metrics.readFailure(OrderCacheMetrics.MERCHANT_ORDER_LIST);
            cacheKey = null;
        }

        PageResult<OrderVO> page = database.get();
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

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }
}
