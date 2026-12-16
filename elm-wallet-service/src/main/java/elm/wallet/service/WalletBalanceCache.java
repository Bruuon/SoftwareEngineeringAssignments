package elm.wallet.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.wallet.mapper.WalletAccountMapper;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 钱包账户余额的读缓存。
 *
 * <p>缓存键复用 virtual_wallets.ledger_version，TTL 与其他钱包缓存一致为 30 秒；余额变动在同一个数据库事务里换版本号完成失效。
 */
@Slf4j
@Component
class WalletBalanceCache {

    private static final Duration TTL = Duration.ofSeconds(30);

    private final WalletAccountMapper accounts;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final WalletCacheMetrics metrics;

    WalletBalanceCache(
            WalletAccountMapper accounts,
            StringRedisTemplate redis,
            ObjectMapper json,
            @Value("${elm.wallet-balance-cache.enabled:true}") boolean enabled,
            WalletCacheMetrics metrics) {
        this.accounts = accounts;
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.metrics = metrics.forCache("wallet-balance");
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
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                var balance = json.readValue(cached, WalletQuery.Balance.class);
                metrics.hit();
                return balance;
            }
            metrics.miss();
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Wallet balance cache read failed", failure);
            metrics.readFailed();
            return database.get();
        }

        var balance = database.get();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(balance), TTL);
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Wallet balance cache write failed", failure);
        }
        return balance;
    }
}
