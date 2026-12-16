package elm.wallet.service;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.wallet.mapper.WalletAccountMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * 钱包账户余额的读缓存。
 *
 * <p>缓存键复用 virtual_wallets.ledger_version，TTL 与其他钱包缓存一致为 30 秒；余额变动在同一个数据库事务里换版本号完成失效。本轮只提交红灯测试，实现留待绿灯提交。
 */
@Component
class WalletBalanceCache {

    WalletBalanceCache(WalletAccountMapper accounts, StringRedisTemplate redis, ObjectMapper json,
            @Value("${elm.wallet-balance-cache.enabled:true}") boolean enabled,
            WalletCacheMetrics metrics) {}

    WalletQuery.Balance read(long owner, String role, Supplier<WalletQuery.Balance> database) {
        return null;
    }
}
