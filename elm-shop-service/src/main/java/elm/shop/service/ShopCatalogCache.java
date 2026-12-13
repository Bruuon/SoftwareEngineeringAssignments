package elm.shop.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@Component
@Slf4j
public class ShopCatalogCache {

    private static final String DIRECTORY_VERSION_KEY = "shop:directory:v1";
    private static final String CATEGORIES_VERSION_PREFIX = "shop:categories:v1:";
    private static final String PRODUCTS_VERSION_PREFIX = "shop:products:v1:";
    private static final String SETMEALS_VERSION_PREFIX = "shop:setmeals:v1:";
    private static final Duration TTL = Duration.ofSeconds(30);

    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json().build();
    private final StringRedisTemplate redis;
    private final Map<Long, Long> dishShopIndex = new ConcurrentHashMap<>();

    public ShopCatalogCache(
            ObjectProvider<StringRedisTemplate> redis,
            @Value("${elm.shop.catalog-cache.enabled:false}") boolean enabled) {
        this.redis = enabled ? redis.getIfAvailable() : null;
    }

    public <T> T readDirectory(String subKey, TypeReference<T> type, Supplier<T> database) {
        return readWithVersion(DIRECTORY_VERSION_KEY, subKey, type, database);
    }

    public void invalidateDirectoryAfterCommit() {
        invalidateVersionAfterCommit(DIRECTORY_VERSION_KEY);
    }

    public <T> T readCategories(
            Long shopId, String subKey, TypeReference<T> type, Supplier<T> database) {
        if (shopId == null) {
            return database.get();
        }
        return readWithVersion(CATEGORIES_VERSION_PREFIX + shopId, subKey, type, database);
    }

    public void invalidateCategoriesAfterCommit(Long shopId) {
        if (shopId != null) {
            invalidateVersionAfterCommit(CATEGORIES_VERSION_PREFIX + shopId);
        }
    }

    public <T> T readProducts(
            Long shopId, String subKey, TypeReference<T> type, Supplier<T> database) {
        if (shopId == null) {
            return database.get();
        }
        return readWithVersion(PRODUCTS_VERSION_PREFIX + shopId, subKey, type, database);
    }

    public void rememberDishShop(Long dishId, Long shopId) {
        if (dishId != null && shopId != null) {
            dishShopIndex.put(dishId, shopId);
        }
    }

    public Long findRememberedShopId(Long dishId) {
        return dishId == null ? null : dishShopIndex.get(dishId);
    }

    public void invalidateProductsAfterCommit(Long shopId) {
        if (shopId != null) {
            invalidateVersionAfterCommit(PRODUCTS_VERSION_PREFIX + shopId);
        }
    }

    public <T> T readSetmeals(
            Long shopId, String subKey, TypeReference<T> type, Supplier<T> database) {
        if (shopId == null) {
            return database.get();
        }
        return readWithVersion(SETMEALS_VERSION_PREFIX + shopId, subKey, type, database);
    }

    public void invalidateSetmealsAfterCommit(Long shopId) {
        if (shopId != null) {
            invalidateVersionAfterCommit(SETMEALS_VERSION_PREFIX + shopId);
        }
    }

    private <T> T readWithVersion(
            String versionKey, String subKey, TypeReference<T> type, Supplier<T> database) {
        if (redis == null) {
            return database.get();
        }

        String key;
        try {
            String version = redis.opsForValue().get(versionKey);
            if (version == null) {
                String candidate = UUID.randomUUID().toString();
                version =
                        Boolean.TRUE.equals(
                                        redis.opsForValue()
                                                .setIfAbsent(versionKey, candidate, TTL))
                                ? candidate
                                : redis.opsForValue().get(versionKey);
            }
            key = version == null ? null : versionKey + ":" + version + ":" + subKey;
            if (key != null) {
                String cached = redis.opsForValue().get(key);
                if (cached != null) {
                    return json.readValue(cached, type);
                }
            }
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Shop catalog cache read failed for {}", versionKey, unavailable);
            key = null;
        }

        T result = database.get();
        if (key != null && result != null) {
            try {
                // 失效前开启的并发读请求只会写回旧版本号下的键，不会被后续新版本读到。
                redis.opsForValue().set(key, json.writeValueAsString(result), TTL);
            } catch (DataAccessException | JsonProcessingException unavailable) {
                log.debug("Shop catalog cache write failed for {}", versionKey, unavailable);
            }
        }
        return result;
    }

    private void invalidateVersionAfterCommit(String versionKey) {
        if (redis == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            deleteVersion(versionKey);
                        }
                    });
        } else {
            deleteVersion(versionKey);
        }
    }

    private void deleteVersion(String versionKey) {
        try {
            redis.delete(versionKey);
        } catch (DataAccessException unavailable) {
            log.warn("Shop catalog cache invalidation failed for {}", versionKey, unavailable);
        }
    }
}
