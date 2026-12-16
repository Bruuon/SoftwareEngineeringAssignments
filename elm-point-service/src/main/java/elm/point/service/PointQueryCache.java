package elm.point.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.point.mapper.PointAccountRow;
import elm.point.mapper.PointLedgerMapper;
import elm.point.vo.PointBalanceVO;
import elm.point.vo.PointTransactionVO;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 积分余额与积分流水的读缓存。
 *
 * <p>缓存键带账户版本号，版本号由积分变动在同一个数据库事务里递增，提交或回滚与账本一致； 因此失效不依赖 Redis，也不需要在事务提交后回调。
 */
@Slf4j
@Component
class PointQueryCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 30 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
    private static final String BALANCE_PREFIX = "point:balance:v1:";
    private static final String TRANSACTIONS_PREFIX = "point:transactions:v1:";
    private static final TypeReference<PageResult<PointTransactionVO>> PAGE = new TypeReference<>() {};

    private final PointLedgerMapper accounts;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final PointCacheMetrics metrics;
    private final Random random;

    @Autowired
    PointQueryCache(PointLedgerMapper accounts, StringRedisTemplate redis, ObjectMapper json,
            @Value("${elm.point-cache.enabled:true}") boolean enabled,
            PointCacheMetrics metrics) {
        this(accounts, redis, json, enabled, metrics, new Random());
    }

    PointQueryCache(PointLedgerMapper accounts, StringRedisTemplate redis, ObjectMapper json,
            boolean enabled, PointCacheMetrics metrics, Random random) {
        this.accounts = accounts;
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.metrics = metrics;
        this.random = random;
    }

    PointBalanceVO readBalance(long userId, Supplier<PointBalanceVO> database) {
        if (!enabled) {
            return database.get();
        }
        PointAccountRow account = accounts.findCacheVersion(userId);
        if (account == null) {
            // 没有积分账户就没有可用的版本号；读路径不为顾客建户，直接回源。
            return database.get();
        }
        String key = BALANCE_PREFIX + account.getId() + ":" + account.getCacheVersion();
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                PointBalanceVO balance = json.readValue(cached, PointBalanceVO.class);
                metrics.hit(PointCacheMetrics.POINT_BALANCE);
                return balance;
            }
            metrics.miss(PointCacheMetrics.POINT_BALANCE);
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Point balance cache read failed", failure);
            metrics.readFailure(PointCacheMetrics.POINT_BALANCE);
            return database.get();
        }

        PointBalanceVO balance = database.get();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(balance), ttl());
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Point balance cache write failed", failure);
        }
        return balance;
    }

    PageResult<PointTransactionVO> readTransactions(long userId, PageQuery query,
            Supplier<PageResult<PointTransactionVO>> database) {
        if (!enabled) {
            return database.get();
        }
        PointAccountRow account = accounts.findCacheVersion(userId);
        if (account == null) {
            return database.get();
        }
        String key = TRANSACTIONS_PREFIX + account.getId() + ":" + account.getCacheVersion()
                + ":" + query.getPage() + ":" + query.getPageSize();
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                PageResult<PointTransactionVO> page = json.readValue(cached, PAGE);
                metrics.hit(PointCacheMetrics.POINT_TRANSACTIONS);
                return page;
            }
            metrics.miss(PointCacheMetrics.POINT_TRANSACTIONS);
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Point transaction cache read failed", failure);
            metrics.readFailure(PointCacheMetrics.POINT_TRANSACTIONS);
            return database.get();
        }

        PageResult<PointTransactionVO> page = database.get();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(page), ttl());
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Point transaction cache write failed", failure);
        }
        return page;
    }

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }

    /**
     * 积分账户变动后换版本号：与账本同一个事务，提交或回滚都一起生效。
     *
     * <p>版本号在数据库里，Redis 不可用不会影响积分变动本身的提交。
     */
    void accountChanged(long accountId) {
        try {
            accounts.updateCacheVersion(accountId, UUID.randomUUID().toString());
        } catch (DataAccessException failure) {
            log.warn("Point cache invalidation failed for account {}", accountId, failure);
            metrics.invalidationFailure(PointCacheMetrics.POINT_BALANCE);
            metrics.invalidationFailure(PointCacheMetrics.POINT_TRANSACTIONS);
            throw failure;
        }
    }
}
