package elm.shop.service;

import com.fasterxml.jackson.core.type.TypeReference;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

@Component
public class ShopCatalogCache {

    public ShopCatalogCache(
            ObjectProvider<StringRedisTemplate> redis,
            @Value("${elm.shop.catalog-cache.enabled:false}") boolean enabled) {}

    public <T> T readDirectory(String subKey, TypeReference<T> type, Supplier<T> database) {
        throw new UnsupportedOperationException("TODO");
    }

    public void invalidateDirectoryAfterCommit() {
        throw new UnsupportedOperationException("TODO");
    }

    public <T> T readCategories(
            Long shopId, String subKey, TypeReference<T> type, Supplier<T> database) {
        throw new UnsupportedOperationException("TODO");
    }

    public void invalidateCategoriesAfterCommit(Long shopId) {
        throw new UnsupportedOperationException("TODO");
    }

    public <T> T readProducts(
            Long shopId, String subKey, TypeReference<T> type, Supplier<T> database) {
        throw new UnsupportedOperationException("TODO");
    }

    public void rememberDishShop(Long dishId, Long shopId) {
        throw new UnsupportedOperationException("TODO");
    }

    public Long findRememberedShopId(Long dishId) {
        throw new UnsupportedOperationException("TODO");
    }

    public void invalidateProductsAfterCommit(Long shopId) {
        throw new UnsupportedOperationException("TODO");
    }

    public <T> T readSetmeals(
            Long shopId, String subKey, TypeReference<T> type, Supplier<T> database) {
        throw new UnsupportedOperationException("TODO");
    }

    public void invalidateSetmealsAfterCommit(Long shopId) {
        throw new UnsupportedOperationException("TODO");
    }
}
