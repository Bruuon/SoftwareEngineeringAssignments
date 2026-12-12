package elm.coupon.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.coupon.entity.CouponTemplate;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Component
@Slf4j
public class ClaimableCouponCache {

    private static final String VERSION_KEY = "coupon:claimable:v1";
    private static final Duration TTL = Duration.ofSeconds(15);
    private static final TypeReference<List<CouponTemplate>> TEMPLATES = new TypeReference<>() {};

    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json().build();
    private final StringRedisTemplate redis;

    public ClaimableCouponCache(ObjectProvider<StringRedisTemplate> redis,
            @Value("${elm.coupon.claimable-cache.enabled:false}") boolean enabled) {
        this.redis = enabled ? redis.getIfAvailable() : null;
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
                    return json.readValue(cached, TEMPLATES);
                }
            }
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Claimable coupon cache read failed", unavailable);
            key = null;
        }

        List<CouponTemplate> templates = database.get();
        if (key != null && templates != null) {
            try {
                // A fill started before an invalidation can only write under the old version.
                redis.opsForValue().set(key, json.writeValueAsString(templates), TTL);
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
            log.warn("Claimable coupon cache invalidation failed", unavailable);
        }
    }
}
