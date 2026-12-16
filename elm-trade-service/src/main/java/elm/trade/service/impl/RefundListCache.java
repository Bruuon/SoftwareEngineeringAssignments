package elm.trade.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageResult;
import elm.trade.dto.RefundQuery;
import elm.trade.vo.RefundDetailVO.RefundSummaryVO;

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
 * 平台端退款/售后队列的读缓存。
 *
 * <p>队列对所有管理员一致，没有“按用户”的查询主体，所以版本键只有一个：
 * {@code trade:refund-list:v1:platform}。数据键在版本键之后拼上状态过滤、订单号、店铺过滤、
 * 页码与每页条数，旧版本的键随 TTL 过期。
 *
 * <p>一条退款可能出现在任意 pending/页码组合里，按数据键逐个删除要穷举所有组合；删一个版本键即可
 * 让整份队列失效，代价只是旧数据键多留 30 秒。
 */
@Slf4j
@Component
public class RefundListCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 30 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
    private static final String VERSION_KEY = "trade:refund-list:v1:platform";
    private static final int MAX_ORDER_NO = 128;
    private static final TypeReference<PageResult<RefundSummaryVO>> PAGE = new TypeReference<>() {};

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final OrderCacheMetrics metrics;
    private final boolean enabled;
    private final Random random;

    @Autowired
    public RefundListCache(StringRedisTemplate redis, ObjectMapper json, OrderCacheMetrics metrics,
            @Value("${elm.refund-list-cache.enabled:true}") boolean enabled) {
        this(redis, json, metrics, enabled, new Random());
    }

    RefundListCache(StringRedisTemplate redis, ObjectMapper json, OrderCacheMetrics metrics,
            boolean enabled, Random random) {
        this.redis = redis;
        this.json = json;
        this.metrics = metrics;
        this.enabled = enabled;
        this.random = random;
    }

    PageResult<RefundSummaryVO> readList(RefundQuery query, Supplier<PageResult<RefundSummaryVO>> database) {
        if (!enabled) {
            return database.get();
        }

        query.normalize();
        String orderNo = query.getOrderNo() == null ? "" : query.getOrderNo().strip();
        if (orderNo.length() > MAX_ORDER_NO) {
            return database.get();
        }

        String cacheKey;
        try {
            String version = redis.opsForValue().get(VERSION_KEY);
            if (version == null) {
                String candidate = UUID.randomUUID().toString();
                if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(VERSION_KEY, candidate, ttl()))) {
                    version = candidate;
                } else {
                    version = redis.opsForValue().get(VERSION_KEY);
                }
            }
            cacheKey = version == null ? null : VERSION_KEY + ":" + version + ":"
                    + query.getPending() + ":" + orderNo + ":" + query.getShopId() + ":"
                    + query.getPage() + ":" + query.getPageSize();
            if (cacheKey != null) {
                String cached = redis.opsForValue().get(cacheKey);
                if (cached != null) {
                    metrics.hit(OrderCacheMetrics.REFUND_LIST);
                    return json.readValue(cached, PAGE);
                }
            }
            metrics.miss(OrderCacheMetrics.REFUND_LIST);
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Refund list cache read failed", unavailable);
            metrics.readFailure(OrderCacheMetrics.REFUND_LIST);
            cacheKey = null;
        }

        PageResult<RefundSummaryVO> page = database.get();
        if (cacheKey != null) {
            try {
                // 版本键被删除后旧键不可达，写入竞态最多留下一个 30 秒内过期的孤立键。
                redis.opsForValue().set(cacheKey, json.writeValueAsString(page), ttl());
            } catch (DataAccessException | JsonProcessingException unavailable) {
                log.debug("Refund list cache write failed", unavailable);
            }
        }
        return page;
    }

    /** 退款任一状态变化后删版本键：提交后执行，失败只计数，不影响业务结果。 */
    void invalidateAfterCommit() {
        if (!enabled) {
            return;
        }
        List<String> keys = List.of(VERSION_KEY);
        Runnable invalidate = () -> {
            try {
                redis.delete(keys);
            } catch (DataAccessException unavailable) {
                log.warn("Refund list cache invalidation failed for keys {}", keys, unavailable);
                metrics.invalidationFailure(OrderCacheMetrics.REFUND_LIST);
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

    static String versionKey() {
        return VERSION_KEY;
    }

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }
}
