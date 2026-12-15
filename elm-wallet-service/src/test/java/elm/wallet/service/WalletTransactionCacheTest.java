package elm.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.wallet.entity.WalletAccount;
import elm.wallet.mapper.WalletAccountMapper;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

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
}
