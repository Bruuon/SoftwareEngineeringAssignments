package elm.trade.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.event.OrderCreatedEvent;
import elm.trade.service.OrderPendingStore;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 订单快照与取消标记存放在 Redis，键按订单主键与订单号区分。 */
@Component
public class RedisOrderPendingStore implements OrderPendingStore {

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public RedisOrderPendingStore(
            StringRedisTemplate redis,
            ObjectMapper json,
            @org.springframework.beans.factory.annotation.Value(
                            "${elm.order-async.pending-ttl-seconds:600}")
                    long ttlSeconds) {
        this.redis = redis;
        this.json = json;
    }

    @Override
    public void save(OrderCreatedEvent event, String shopName) {
        throw new UnsupportedOperationException();
    }

    @Override
    public PendingOrder find(Long orderId) {
        return null;
    }

    @Override
    public void remove(Long orderId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void markCancelled(String orderNo) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isCancelled(String orderNo) {
        return false;
    }

    @Override
    public void clearCancelled(String orderNo) {
        throw new UnsupportedOperationException();
    }
}
