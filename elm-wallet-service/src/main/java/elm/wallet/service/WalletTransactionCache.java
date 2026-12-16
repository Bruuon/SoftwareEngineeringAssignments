package elm.wallet.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.wallet.mapper.WalletAccountMapper;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;

@Slf4j
@Component
class WalletTransactionCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    /** TTL 抖动幅度：基线的 10%，只往短的一侧抖，避免越过 30 秒的既有上界。 */
    private static final int TTL_JITTER_MILLIS = (int) (TTL.toMillis() / 10);
    private static final TypeReference<PageResult<WalletQuery.Entry>> PAGE = new TypeReference<>() {};

    private final WalletAccountMapper accounts;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final WalletCacheMetrics metrics;
    private final Random random;

    @Autowired
    WalletTransactionCache(WalletAccountMapper accounts, StringRedisTemplate redis, ObjectMapper json,
            @Value("${elm.wallet-transaction-cache.enabled:false}") boolean enabled,
            WalletCacheMetrics metrics) {
        this(accounts, redis, json, enabled, metrics, new Random());
    }

    WalletTransactionCache(WalletAccountMapper accounts, StringRedisTemplate redis, ObjectMapper json,
            boolean enabled, WalletCacheMetrics metrics, Random random) {
        this.accounts = accounts;
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.metrics = metrics;
        this.random = random;
    }

    PageResult<WalletQuery.Entry> read(long owner, String role, PageQuery query, String type,
            LongSupplier ensureWallet, LongFunction<PageResult<WalletQuery.Entry>> database) {
        if (!enabled || type.length() > 32) {
            return database.apply(ensureWallet.getAsLong());
        }

        var wallet = accounts.findLedgerVersion(owner, role);
        if (wallet == null) {
            return database.apply(ensureWallet.getAsLong());
        }
        String key = "wallet:transactions:v1:" + wallet.getId() + ":" + wallet.getLedgerVersion()
                + ":" + query.getPage() + ":" + query.getPageSize() + ":" + type;
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                var page = json.readValue(cached, PAGE);
                metrics.hit();
                return page;
            }
            metrics.miss();
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Wallet transaction cache read failed", failure);
            metrics.readFailed();
            return database.apply(wallet.getId());
        }

        var page = database.apply(wallet.getId());
        try {
            redis.opsForValue().set(key, json.writeValueAsString(page), ttl());
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Wallet transaction cache write failed", failure);
        }
        return page;
    }

    /** 每次写入独立抖动：同批键不再同时过期。 */
    private Duration ttl() {
        return TTL.minusMillis(random.nextInt(TTL_JITTER_MILLIS + 1));
    }

    void ledgerChanged(Long from, Long to) {
        Set<Long> wallets = new LinkedHashSet<>();
        if (from != null) {
            wallets.add(from);
        }
        if (to != null) {
            wallets.add(to);
        }
        if (!wallets.isEmpty()) {
            // The version commits or rolls back with the ledger, including on Seata participants.
            try {
                accounts.updateLedgerVersion(wallets, UUID.randomUUID().toString());
            } catch (DataAccessException failure) {
                log.warn("Wallet transaction cache invalidation failed", failure);
                metrics.invalidationFailed();
                throw failure;
            }
        }
    }
}
