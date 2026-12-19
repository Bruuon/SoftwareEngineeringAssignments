package elm.trade.service.impl;

import elm.api.client.ShopClient;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.common.ItemType;
import elm.common.exception.BusinessException;
import elm.trade.entity.OrderDetail;
import elm.trade.service.StockReservation;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 基于 Redis + Lua 的库存预扣实现。
 *
 * <p>库存键第一次使用时从商品服务加载，之后所有扣减都在 Redis 内完成；Lua 脚本把"读库存 + 判断 + 扣减"合成一次原子执行，
 * 并发下单不会出现超卖。预扣凭证记录订单号与明细数量，取消、消费失败或超时都据此回补。
 */
@Slf4j
@Component
public class RedisStockReservation implements StockReservation {

    static final String STOCK_KEY_PREFIX = "trade:stock:v1:dish:";
    static final String RESERVATION_KEY_PREFIX = "trade:stock:v1:reservation:";
    static final String RESERVATIONS_KEY = "trade:stock:v1:reservations";

    private static final Duration STOCK_TTL = Duration.ofHours(1);
    private static final long RESERVATION_HASH_EXTRA_TTL_SECONDS = 3600L;

    private static final DefaultRedisScript<Long> RESERVE_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    local stock = tonumber(redis.call('GET', KEYS[1]))
                    if stock == nil then
                        return -1
                    end
                    local need = tonumber(ARGV[1])
                    if stock < need then
                        return 0
                    end
                    redis.call('DECRBY', KEYS[1], need)
                    return 1
                    """,
                    Long.class);

    private static final DefaultRedisScript<Long> RESTORE_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    if redis.call('EXISTS', KEYS[1]) == 1 then
                        redis.call('INCRBY', KEYS[1], ARGV[1])
                        return 1
                    end
                    return 0
                    """,
                    Long.class);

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
        Map<Long, Integer> quantities = dishQuantities(details);
        if (quantities.isEmpty()) {
            return null;
        }
        List<Long> deducted = new ArrayList<>();
        try {
            for (Long dishId : quantities.keySet()) {
                ensureLoaded(dishId);
            }
            for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
                long result = deduct(entry.getKey(), entry.getValue());
                if (result != 1) {
                    restoreDeducted(deducted, quantities);
                    throw new BusinessException("商品库存不足");
                }
                deducted.add(entry.getKey());
            }
        } catch (DataAccessException unavailable) {
            restoreDeducted(deducted, quantities);
            log.warn("Redis 库存预扣失败 orderNo={}", orderNo, unavailable);
            throw new BusinessException("库存服务繁忙，请稍后重试");
        }

        String reservationId = UUID.randomUUID().toString();
        String key = RESERVATION_KEY_PREFIX + reservationId;
        Map<String, String> record = new LinkedHashMap<>();
        record.put("orderNo", orderNo == null ? "" : orderNo);
        record.put("orderId", orderId == null ? "" : orderId.toString());
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            record.put(entry.getKey().toString(), entry.getValue().toString());
        }
        try {
            redis.opsForHash().putAll(key, record);
            // 预扣哈希键的过期时间必须明显长于超时扫描阈值，确保扫描回补时仍能读到各菜品预扣数量。
            redis.expire(key, Duration.ofSeconds(ttlSeconds + RESERVATION_HASH_EXTRA_TTL_SECONDS));
            redis.opsForZSet()
                    .add(
                            RESERVATIONS_KEY,
                            reservationId,
                            (double) (System.currentTimeMillis() / 1000 + ttlSeconds));
        } catch (DataAccessException unavailable) {
            restoreDeducted(deducted, quantities);
            log.warn("Redis 预扣凭证写入失败 orderNo={}", orderNo, unavailable);
            throw new BusinessException("库存服务繁忙，请稍后重试");
        }
        return reservationId;
    }

    private long deduct(Long dishId, int quantity) {
        String key = STOCK_KEY_PREFIX + dishId;
        Long result = redis.execute(RESERVE_SCRIPT, List.of(key), Integer.toString(quantity));
        if (result != null && result == -1L) {
            // 库存键过期：重新从数据库加载后再试一次
            redis.delete(key);
            ensureLoaded(dishId);
            result = redis.execute(RESERVE_SCRIPT, List.of(key), Integer.toString(quantity));
        }
        return result == null ? 0L : result;
    }

    private void ensureLoaded(Long dishId) {
        String key = STOCK_KEY_PREFIX + dishId;
        if (redis.opsForValue().get(key) != null) {
            return;
        }
        ItemPriceSnapshotDTO item = shopClient.item(ItemType.DISH, dishId);
        if (item == null) {
            throw new BusinessException("商品不存在或已下架，无法下单");
        }
        int stock = item.getStock() == null ? 0 : item.getStock();
        redis.opsForValue().setIfAbsent(key, Integer.toString(stock), STOCK_TTL);
    }

    private void restoreDeducted(List<Long> deducted, Map<Long, Integer> quantities) {
        for (Long dishId : deducted) {
            try {
                restoreOne(dishId, quantities.get(dishId));
            } catch (DataAccessException unavailable) {
                log.warn("回补 Redis 库存失败 dishId={}", dishId, unavailable);
            }
        }
    }

    @Override
    public void confirm(String reservationId) {
        if (reservationId == null) {
            return;
        }
        try {
            redis.delete(List.of(RESERVATION_KEY_PREFIX + reservationId));
            redis.opsForZSet().remove(RESERVATIONS_KEY, reservationId);
        } catch (DataAccessException unavailable) {
            log.warn("确认库存预扣失败 reservationId={}", reservationId, unavailable);
        }
    }

    @Override
    public void release(String reservationId) {
        if (reservationId == null) {
            return;
        }
        String key = RESERVATION_KEY_PREFIX + reservationId;
        try {
            Map<Object, Object> record = redis.opsForHash().entries(key);
            if (record != null) {
                for (Map.Entry<Object, Object> entry : record.entrySet()) {
                    Long dishId = parseLong(entry.getKey());
                    Integer quantity = parseInt(entry.getValue());
                    if (dishId == null || quantity == null) {
                        continue;
                    }
                    restoreOne(dishId, quantity);
                }
            }
            redis.delete(List.of(key));
            redis.opsForZSet().remove(RESERVATIONS_KEY, reservationId);
        } catch (DataAccessException unavailable) {
            log.warn("回补预扣库存失败 reservationId={}", reservationId, unavailable);
        }
    }

    @Override
    public void restore(List<OrderDetail> details) {
        for (Map.Entry<Long, Integer> entry : dishQuantities(details).entrySet()) {
            try {
                restoreOne(entry.getKey(), entry.getValue());
            } catch (DataAccessException unavailable) {
                log.warn("回补 Redis 库存失败 dishId={}", entry.getKey(), unavailable);
            }
        }
    }

    private void restoreOne(Long dishId, int quantity) {
        redis.execute(RESTORE_SCRIPT, List.of(STOCK_KEY_PREFIX + dishId), Integer.toString(quantity));
    }

    @Override
    public List<String> expiredReservationIds() {
        try {
            var ids =
                    redis.opsForZSet()
                            .rangeByScore(
                                    RESERVATIONS_KEY, 0, (double) (System.currentTimeMillis() / 1000));
            return ids == null ? List.of() : new ArrayList<>(ids);
        } catch (DataAccessException unavailable) {
            log.warn("读取超时库存预扣失败", unavailable);
            return List.of();
        }
    }

    @Override
    public String orderNoOf(String reservationId) {
        String orderNo = hashField(reservationId, "orderNo");
        return orderNo == null || orderNo.isBlank() ? null : orderNo;
    }

    @Override
    public Long orderIdOf(String reservationId) {
        return parseLong(hashField(reservationId, "orderId"));
    }

    private String hashField(String reservationId, String field) {
        if (reservationId == null) {
            return null;
        }
        try {
            Object value = redis.opsForHash().get(RESERVATION_KEY_PREFIX + reservationId, field);
            return value == null ? null : value.toString();
        } catch (DataAccessException unavailable) {
            return null;
        }
    }

    private static Map<Long, Integer> dishQuantities(List<OrderDetail> details) {
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        if (details == null) {
            return quantities;
        }
        for (OrderDetail detail : details) {
            if (!Objects.equals(detail.getItemType(), ItemType.DISH)
                    || detail.getDishId() == null
                    || detail.getQuantity() == null
                    || detail.getQuantity() <= 0) {
                continue;
            }
            quantities.merge(detail.getDishId(), detail.getQuantity(), Integer::sum);
        }
        return quantities;
    }

    private static Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Integer parseInt(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
