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
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;

@Component
@Slf4j
public class ClaimableCouponCache {

    private static final String VERSION_KEY = "coupon:claimable:v1";
    private static final Duration TTL = Duration.ofSeconds(15);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 15 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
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

        String key;
        try {
            String version = redis.opsForValue().get(VERSION_KEY);
            if (version == null) {
                String candidate = UUID.randomUUID().toString();
                version = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(VERSION_KEY, candidate, TTL))
                        ? candidate : redis.opsForValue().get(VERSION_KEY);
            }
            key = version == null ? null : VERSION_KEY + ":" + version + ":" + shopId;
            if (key != null) {
                String cached = redis.opsForValue().get(key);
                if (cached != null) {
                    List<CouponTemplate> templates = json.readValue(cached, TEMPLATES);
                    metrics.hit();
                    return templates;
                }
            }
            // 版本键和数据键都读通了，只是没有缓存数据：算一次未命中
            metrics.miss();
        } catch (DataAccessException | JsonProcessingException unavailable) {
            metrics.readFailure();
            log.debug("Claimable coupon cache read failed", unavailable);
            key = null;
        }

        List<CouponTemplate> templates = database.get();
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
