package elm.wallet.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.stereotype.Component;

/** 交易流水缓存的命中与失败计数，统一带 cache=wallet-transactions 标签。 */
@Component
class WalletCacheMetrics {

    private static final String CACHE = "wallet-transactions";

    private final Counter hits;
    private final Counter misses;
    private final Counter readFailures;
    private final Counter invalidationFailures;

    WalletCacheMetrics(MeterRegistry meters) {
        hits = counter(meters, "elm.cache.hits");
        misses = counter(meters, "elm.cache.misses");
        readFailures = counter(meters, "elm.cache.read.failures");
        invalidationFailures = counter(meters, "elm.cache.invalidation.failures");
    }

    void hit() {
        hits.increment();
    }

    void miss() {
        misses.increment();
    }

    void readFailed() {
        readFailures.increment();
    }

    void invalidationFailed() {
        invalidationFailures.increment();
    }

    private static Counter counter(MeterRegistry meters, String name) {
        return Counter.builder(name).tag("cache", CACHE).register(meters);
    }
}
