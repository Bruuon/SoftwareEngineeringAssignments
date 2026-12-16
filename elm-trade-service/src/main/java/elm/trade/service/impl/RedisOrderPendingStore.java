package elm.trade.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.event.OrderCreatedEvent;
import elm.trade.service.OrderPendingStore;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** 订单快照与取消标记存放在 Redis，键按订单主键与订单号区分。 */
@Slf4j
@Component
public class RedisOrderPendingStore implements OrderPendingStore {

    private static final String PENDING_PREFIX = "trade:order-pending:v1:";
    private static final String CANCELLED_PREFIX = "trade:order-cancelled:v1:";

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final Duration ttl;

    public RedisOrderPendingStore(
            StringRedisTemplate redis,
            ObjectMapper json,
            @Value("${elm.order-async.pending-ttl-seconds:600}") long ttlSeconds) {
        this.redis = redis;
        this.json = json;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    @Override
    public void save(OrderCreatedEvent event, String shopName) {
        if (event == null || event.getOrderId() == null) {
            return;
        }
        try {
            redis.opsForValue()
                    .set(
                            PENDING_PREFIX + event.getOrderId(),
                            json.writeValueAsString(new Snapshot(shopName, event)),
                            ttl);
        } catch (DataAccessException | com.fasterxml.jackson.core.JsonProcessingException unavailable) {
            // 快照只是详情接口的兜底，写失败不影响下单本身
            log.warn("订单快照写入失败 orderId={}", event.getOrderId(), unavailable);
        }
    }

    @Override
    public PendingOrder find(Long orderId) {
        if (orderId == null) {
            return null;
        }
        try {
            String raw = redis.opsForValue().get(PENDING_PREFIX + orderId);
            if (raw == null) {
                return null;
            }
            Snapshot snapshot = json.readValue(raw, Snapshot.class);
            return new PendingOrder(snapshot.getShopName(), snapshot.getEvent());
        } catch (com.fasterxml.jackson.core.JsonProcessingException | RuntimeException unavailable) {
            log.debug("订单快照读取失败 orderId={}", orderId, unavailable);
            return null;
        }
    }

    @Override
    public void remove(Long orderId) {
        if (orderId == null) {
            return;
        }
        try {
            redis.delete(PENDING_PREFIX + orderId);
        } catch (DataAccessException unavailable) {
            log.warn("订单快照删除失败 orderId={}", orderId, unavailable);
        }
    }

    @Override
    public void markCancelled(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            return;
        }
        try {
            redis.opsForValue().set(CANCELLED_PREFIX + orderNo, "1", ttl);
        } catch (DataAccessException unavailable) {
            log.warn("订单取消标记写入失败 orderNo={}", orderNo, unavailable);
        }
    }

    @Override
    public boolean isCancelled(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(CANCELLED_PREFIX + orderNo));
        } catch (DataAccessException unavailable) {
            return false;
        }
    }

    @Override
    public void clearCancelled(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            return;
        }
        try {
            redis.delete(CANCELLED_PREFIX + orderNo);
        } catch (DataAccessException unavailable) {
            log.warn("订单取消标记删除失败 orderNo={}", orderNo, unavailable);
        }
    }

    static class Snapshot {

        private String shopName;
        private OrderCreatedEvent event;

        public Snapshot() {}

        public Snapshot(String shopName, OrderCreatedEvent event) {
            this.shopName = shopName;
            this.event = event;
        }

        public String getShopName() {
            return shopName;
        }

        public void setShopName(String shopName) {
            this.shopName = shopName;
        }

        public OrderCreatedEvent getEvent() {
            return event;
        }

        public void setEvent(OrderCreatedEvent event) {
            this.event = event;
        }
    }
}
