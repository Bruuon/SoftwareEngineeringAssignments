package elm.point.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.stereotype.Component;

/** 积分余额与流水缓存的命中、未命中与失败计数，统一带 {@code cache} 标签区分两条读路径。 */
@Component
class PointCacheMetrics {

    static final String POINT_BALANCE = "point-balance";
    static final String POINT_TRANSACTIONS = "point-transactions";

    private final MeterRegistry meters;

    PointCacheMetrics(MeterRegistry meters) {
        this.meters = meters;
    }

    void hit(String cache) {
        counter("elm.cache.hits", cache).increment();
    }

    void miss(String cache) {
        counter("elm.cache.misses", cache).increment();
    }

    void readFailure(String cache) {
        counter("elm.cache.read.failures", cache).increment();
    }

    void invalidationFailure(String cache) {
        counter("elm.cache.invalidation.failures", cache).increment();
    }

    private Counter counter(String name, String cache) {
        return Counter.builder(name).tag("cache", cache).register(meters);
    }
}
