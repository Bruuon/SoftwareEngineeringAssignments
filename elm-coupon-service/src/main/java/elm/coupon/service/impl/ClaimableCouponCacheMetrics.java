package elm.coupon.service.impl;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.stereotype.Component;

/**
 * 领券中心缓存的命中、未命中与失败计数。
 *
 * <p>所有指标统一带 {@code cache=claimable-coupons} 标签，Prometheus 侧可以按缓存实例聚合； 读失败和失效失败分开计数，方便区分"缓存退化"和"数据变更没生效"。
 */
@Component
class ClaimableCouponCacheMetrics {

    static final String CACHE = "claimable-coupons";

    private final Counter hits;
    private final Counter misses;
    private final Counter readFailures;
    private final Counter invalidationFailures;

    ClaimableCouponCacheMetrics(MeterRegistry registry) {
        this.hits = counter(registry, "elm.cache.hits");
        this.misses = counter(registry, "elm.cache.misses");
        this.readFailures = counter(registry, "elm.cache.read.failures");
        this.invalidationFailures = counter(registry, "elm.cache.invalidation.failures");
    }

    private static Counter counter(MeterRegistry registry, String name) {
        return Counter.builder(name).tag("cache", CACHE).register(registry);
    }

    void hit() {
        hits.increment();
    }

    void miss() {
        misses.increment();
    }

    void readFailure() {
        readFailures.increment();
    }

    void invalidationFailure() {
        invalidationFailures.increment();
    }
}
