package elm.trade.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.trade.vo.OrderDetailVO;

import io.seata.core.context.RootContext;
import io.seata.tm.api.transaction.TransactionHookAdapter;
import io.seata.tm.api.transaction.TransactionHookManager;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Component
public class OrderDetailCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    private static final String LOADING = "loading:";
    private static final DefaultRedisScript<Long> STORE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3]) and 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;

    public OrderDetailCache(StringRedisTemplate redis, ObjectMapper json,
            @Value("${elm.order-detail-cache.enabled:false}") boolean enabled) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
    }

    OrderDetailVO read(Long userId, Long orderId, Supplier<OrderDetailVO> database) {
        if (!enabled || userId == null) {
            return database.get();
        }
        String key = key(userId, orderId);
        String ticket = LOADING + UUID.randomUUID();
        boolean canStore;
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null && !cached.startsWith(LOADING)) {
                return json.readValue(cached, OrderDetailVO.class);
            }
            canStore = cached == null && Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, ticket, TTL));
        } catch (DataAccessException | JsonProcessingException unavailable) {
            log.debug("Order detail cache read failed", unavailable);
            return database.get();
        }
        OrderDetailVO detail = database.get();
        if (canStore) {
            try {
                // A concurrent commit can delete this ticket while the database read is in flight.
                redis.execute(STORE, List.of(key), ticket, json.writeValueAsString(detail),
                        Long.toString(TTL.toSeconds()));
            } catch (DataAccessException | JsonProcessingException unavailable) {
                log.debug("Order detail cache write failed", unavailable);
            }
        }
        return detail;
    }

    void invalidateAfterCommit(Long userId, Long orderId) {
        if (!enabled) {
            return;
        }
        Runnable invalidate = () -> {
            try {
                redis.delete(key(userId, orderId));
            } catch (DataAccessException unavailable) {
                log.warn("Order detail cache invalidation failed for order {}", orderId, unavailable);
            }
        };
        if (RootContext.inGlobalTransaction()) {
            TransactionHookManager.registerHook(new TransactionHookAdapter() {
                @Override
                public void afterCommit() {
                    invalidate.run();
                }

                @Override
                public void afterRollback() {
                    invalidate.run();
                }
            });
        } else if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidate.run();
                }
            });
        } else {
            invalidate.run();
        }
    }

    private static String key(Long userId, Long orderId) {
        return "trade:order-detail:v1:" + userId + ":" + orderId;
    }
}
