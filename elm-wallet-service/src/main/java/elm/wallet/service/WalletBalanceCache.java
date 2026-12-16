package elm.wallet.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.wallet.mapper.WalletAccountMapper;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

/**
 * 钱包账户余额的读缓存。
 *
 * <p>缓存键复用 virtual_wallets.ledger_version，TTL 与其他钱包缓存一致（30 秒基线，10% 向下抖动）；余额变动在同一个数据库事务里换版本号完成失效。
 */
@Slf4j
@Component
class WalletBalanceCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 30 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
    private static final String LOADING = "loading:";
    /** 占位票寿命：只覆盖一次回源，持有者异常退出时最多锁住 key 这么久。 */
    private static final Duration LOADING_TTL = Duration.ofSeconds(2);
    private static final long WAIT_STEP_NANOS = Duration.ofMillis(20).toNanos();
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final WalletAccountMapper accounts;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final WalletCacheMetrics metrics;
    private final Random random;

    @Autowired
    WalletBalanceCache(
            WalletAccountMapper accounts,
            StringRedisTemplate redis,
            ObjectMapper json,
            @Value("${elm.wallet-balance-cache.enabled:true}") boolean enabled,
            WalletCacheMetrics metrics) {
        this(accounts, redis, json, enabled, metrics, new Random());
    }

    WalletBalanceCache(
            WalletAccountMapper accounts,
            StringRedisTemplate redis,
            ObjectMapper json,
            boolean enabled,
            WalletCacheMetrics metrics,
            Random random) {
        this.accounts = accounts;
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.metrics = metrics.forCache("wallet-balance");
        this.random = random;
    }

    WalletQuery.Balance read(long owner, String role, Supplier<WalletQuery.Balance> database) {
        if (!enabled) {
            return database.get();
        }
        var wallet = accounts.findLedgerVersion(owner, role);
        if (wallet == null) {
            // 还没开户时版本号不存在，由回源查询顺带建户。
            return database.get();
        }
        String key = "wallet:balance:v1:" + wallet.getId() + ":" + wallet.getLedgerVersion();
        String ticket = null;
        boolean ticketOwner = false;
        try {
            long deadline = System.nanoTime() + LOADING_TTL.toNanos();
            String cached = redis.opsForValue().get(key);
            if (cached != null && !cached.startsWith(LOADING)) {
                var balance = json.readValue(cached, WalletQuery.Balance.class);
                metrics.hit();
                return balance;
            }
            if (cached != null) {
                // 别的请求正持有占位票：等它填充，票过期还没值就自己回源。
                cached = awaitFill(key, deadline);
                if (cached != null) {
                    return json.readValue(cached, WalletQuery.Balance.class);
                }
            }
            ticket = LOADING + UUID.randomUUID();
            ticketOwner = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, ticket, LOADING_TTL));
            if (!ticketOwner) {
                cached = awaitFill(key, deadline);
                if (cached != null) {
                    return json.readValue(cached, WalletQuery.Balance.class);
                }
            }
            metrics.miss();
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Wallet balance cache read failed", failure);
            metrics.readFailed();
            return database.get();
        }

        WalletQuery.Balance balance;
        try {
            balance = database.get();
        } catch (RuntimeException failure) {
            releaseQuietly(key, ticket, ticketOwner);
            throw failure;
        }
        try {
            redis.opsForValue().set(key, json.writeValueAsString(balance), ttl());
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Wallet balance cache write failed", failure);
        }
        return balance;
    }

    /** 占位票期间轮询等待：返回别人写好的值；票消失或过期返回 null，交给调用方自己回源。 */
    private String awaitFill(String key, long deadlineNanos) {
        while (System.nanoTime() < deadlineNanos) {
            String value = redis.opsForValue().get(key);
            if (value == null || !value.startsWith(LOADING)) {
                return value;
            }
            LockSupport.parkNanos(WAIT_STEP_NANOS);
        }
        return null;
    }

    /** 回源失败时立刻清掉自己的占位票，别让后续请求等到票过期；只删自己的那张。 */
    private void releaseQuietly(String key, String ticket, boolean ticketOwner) {
        if (!ticketOwner || key == null) {
            return;
        }
        try {
            redis.execute(RELEASE, List.of(key), ticket);
        } catch (DataAccessException unavailable) {
            log.debug("Wallet balance cache ticket release failed for key {}", key, unavailable);
        }
    }

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }
}
