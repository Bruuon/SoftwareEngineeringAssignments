package elm.coupon.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.coupon.entity.CouponTemplate;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

@Component
@Slf4j
public class ClaimableCouponCache {

    private static final String VERSION_KEY = "coupon:claimable:v1";
    private static final Duration TTL = Duration.ofSeconds(15);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 15 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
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
    private static final TypeReference<List<CouponTemplate>> TEMPLATES = new TypeReference<>() {};

    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json().build();
    private final StringRedisTemplate redis;
    private final ClaimableCouponCacheMetrics metrics;
    private final Random random;

    /** 不走 Spring 上下文直接构造时（单测）用空注册表，指标不影响缓存行为。 */
    public ClaimableCouponCache(ObjectProvider<StringRedisTemplate> redis,
            @Value("${elm.coupon.claimable-cache.enabled:false}") boolean enabled) {
        this(redis, enabled, new ClaimableCouponCacheMetrics(new SimpleMeterRegistry()), new Random());
    }

    @Autowired
    public ClaimableCouponCache(ObjectProvider<StringRedisTemplate> redis,
            @Value("${elm.coupon.claimable-cache.enabled:false}") boolean enabled,
            ClaimableCouponCacheMetrics metrics) {
        this(redis, enabled, metrics, new Random());
    }

    ClaimableCouponCache(ObjectProvider<StringRedisTemplate> redis, boolean enabled,
            ClaimableCouponCacheMetrics metrics, Random random) {
        this.redis = enabled ? redis.getIfAvailable() : null;
        this.metrics = metrics;
        this.random = random;
    }

    List<CouponTemplate> read(Long shopId, Supplier<List<CouponTemplate>> database) {
        if (redis == null) {
            return database.get();
        }

        String key = null;
        String ticket = null;
        boolean owner = false;
        try {
            String version = redis.opsForValue().get(VERSION_KEY);
            if (version == null) {
                String candidate = UUID.randomUUID().toString();
                version = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(VERSION_KEY, candidate, TTL))
                        ? candidate : redis.opsForValue().get(VERSION_KEY);
            }
            key = version == null ? null : VERSION_KEY + ":" + version + ":" + shopId;
            if (key != null) {
                long deadline = System.nanoTime() + LOADING_TTL.toNanos();
                String cached = redis.opsForValue().get(key);
                if (cached != null && !cached.startsWith(LOADING)) {
                    List<CouponTemplate> templates = json.readValue(cached, TEMPLATES);
                    metrics.hit();
                    return templates;
                }
                if (cached != null) {
                    // 别的请求正持有占位票：等它填充，票过期还没值就自己回源。
                    cached = awaitFill(key, deadline);
                    if (cached != null) {
                        return json.readValue(cached, TEMPLATES);
                    }
                }
                ticket = LOADING + UUID.randomUUID();
                owner = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, ticket, LOADING_TTL));
                if (!owner) {
                    cached = awaitFill(key, deadline);
                    if (cached != null) {
                        return json.readValue(cached, TEMPLATES);
                    }
                }
            }
            // 版本键和数据键都读通了，只是没有缓存数据：算一次未命中
            metrics.miss();
        } catch (DataAccessException | JsonProcessingException unavailable) {
            metrics.readFailure();
            log.debug("Claimable coupon cache read failed", unavailable);
            key = null;
        }

        List<CouponTemplate> templates;
        try {
            templates = database.get();
        } catch (RuntimeException failure) {
            releaseQuietly(key, ticket, owner);
            throw failure;
        }
        if (key != null && templates != null) {
            try {
                // A fill started before an invalidation can only write under the old version.
                redis.opsForValue().set(key, json.writeValueAsString(templates), ttl());
            } catch (DataAccessException | JsonProcessingException unavailable) {
                log.debug("Claimable coupon cache write failed", unavailable);
            }
        }
        return templates;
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
            log.debug("Claimable coupon cache ticket release failed for key {}", key, unavailable);
        }
    }

    void invalidateAfterCommit() {
        if (redis == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidate();
                }
            });
        } else {
            invalidate();
        }
    }

    private void invalidate() {
        try {
            redis.delete(VERSION_KEY);
        } catch (DataAccessException unavailable) {
            metrics.invalidationFailure();
            log.warn("Claimable coupon cache invalidation failed", unavailable);
        }
    }

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }
}
