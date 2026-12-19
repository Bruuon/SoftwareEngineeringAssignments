package elm.trade.service.impl;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.stereotype.Component;

/** 订单缓存指标：命中、未命中、读失败和失效失败，统一用 {@code cache} 标签区分订单列表与订单详情。 */
@Component
public class OrderCacheMetrics {

    static final String ORDER_LIST = "order-list";
    static final String ORDER_DETAIL = "order-detail";
    static final String MERCHANT_ORDER_LIST = "merchant-order-list";
    static final String REFUND_LIST = "refund-list";

    private final MeterRegistry meters;

    public OrderCacheMetrics(MeterRegistry meters) {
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
