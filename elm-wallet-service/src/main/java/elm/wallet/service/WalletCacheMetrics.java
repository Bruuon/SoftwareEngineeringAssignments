package elm.wallet.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 钱包缓存的命中与失败计数，按 cache 标签区分交易流水与账户余额。 */
@Component
class WalletCacheMetrics {

    private final MeterRegistry meters;
    private final String cache;

    private final Counter hits;
    private final Counter misses;
    private final Counter readFailures;
    private final Counter invalidationFailures;

    @Autowired
    WalletCacheMetrics(MeterRegistry meters) {
        this(meters, "wallet-transactions");
    }

    WalletCacheMetrics(MeterRegistry meters, String cache) {
        this.meters = meters;
        this.cache = cache;
        hits = counter(meters, cache, "elm.cache.hits");
        misses = counter(meters, cache, "elm.cache.misses");
        readFailures = counter(meters, cache, "elm.cache.read.failures");
        invalidationFailures = counter(meters, cache, "elm.cache.invalidation.failures");
    }

    /** 同一个注册表上另一份缓存（另一组 cache 标签）的计数器。 */
    WalletCacheMetrics forCache(String name) {
        return name.equals(cache) ? this : new WalletCacheMetrics(meters, name);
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

    private static Counter counter(MeterRegistry meters, String cache, String name) {
        return Counter.builder(name).tag("cache", cache).register(meters);
    }
}
