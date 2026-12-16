package elm.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.wallet.entity.WalletAccount;
import elm.wallet.mapper.WalletAccountMapper;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import java.time.Duration;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class WalletTransactionCacheTest {

    @Test
    void redisConnectionFailureReturnsDatabasePage() {
        var accounts = mock(WalletAccountMapper.class);
        var redis = mock(StringRedisTemplate.class);
        var wallet = new WalletAccount();
        wallet.setId(10L);
        wallet.setLedgerVersion("version");
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(wallet);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Unavailable"));
        var cache = new WalletTransactionCache(accounts, redis, new ObjectMapper(), true,
                new WalletCacheMetrics(new SimpleMeterRegistry()));
        var databasePage = new PageResult<WalletQuery.Entry>(List.of(), 0L, 1, 10);

        assertThat(cache.read(7, "CUSTOMER", new PageQuery(), "", () -> {
            throw new AssertionError("Existing wallet should not require account creation");
        }, id -> {
            assertThat(id).isEqualTo(10L);
            return databasePage;
        })).isSameAs(databasePage);
    }

    @Test
    void ttlIsJitteredWithinTwentySevenToThirtySeconds() {
        var accounts = mock(WalletAccountMapper.class);
        var wallet = new WalletAccount();
        wallet.setId(10L);
        wallet.setLedgerVersion("version");
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(wallet);
        var redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        var cache = new WalletTransactionCache(accounts, redis, new ObjectMapper(), true,
                new WalletCacheMetrics(new SimpleMeterRegistry()), new Random(7));
        var page = new PageResult<WalletQuery.Entry>(List.of(), 0L, 1, 10);
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);

        for (int i = 0; i < 20; i++) {
            cache.read(7, "CUSTOMER", new PageQuery(), "", () -> {
                throw new AssertionError("Existing wallet should not require account creation");
            }, id -> page);
        }

        verify(values, times(20)).set(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl)
                .as("钱包流水缓存 TTL 必须落在 27～30 秒")
                .isBetween(Duration.ofSeconds(27), Duration.ofSeconds(30)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }
}
