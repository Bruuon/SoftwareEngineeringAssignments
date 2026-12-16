package elm.trade.service.impl;

import elm.api.client.ShopClient;
import elm.trade.entity.OrderDetail;
import elm.trade.service.StockReservation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/** 基于 Redis + Lua 的库存预扣实现。 */
@Component
public class RedisStockReservation implements StockReservation {

    static final String STOCK_KEY_PREFIX = "trade:stock:v1:dish:";
    static final String RESERVATION_KEY_PREFIX = "trade:stock:v1:reservation:";
    static final String RESERVATIONS_KEY = "trade:stock:v1:reservations";

    private final StringRedisTemplate redis;
    private final ShopClient shopClient;
    private final long ttlSeconds;

    public RedisStockReservation(
            StringRedisTemplate redis,
            ShopClient shopClient,
            @Value("${elm.order-async.stock.reservation-ttl-seconds:300}") long ttlSeconds) {
        this.redis = redis;
        this.shopClient = shopClient;
        this.ttlSeconds = ttlSeconds;
    }

    @Override
    public String reserve(String orderNo, Long orderId, List<OrderDetail> details) {
        return null;
    }

    @Override
    public void confirm(String reservationId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void release(String reservationId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void restore(List<OrderDetail> details) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<String> expiredReservationIds() {
        return List.of();
    }

    @Override
    public String orderNoOf(String reservationId) {
        return null;
    }

    @Override
    public Long orderIdOf(String reservationId) {
        return null;
    }
}
