package elm.point.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.point.mapper.PointAccountRow;
import elm.point.mapper.PointLedgerMapper;
import elm.point.vo.PointBalanceVO;
import elm.point.vo.PointTransactionVO;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

/** Redis 不可用时，两条读路径都必须回源数据库，并记一次读失败。 */
class PointQueryCacheTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final PointCacheMetrics metrics = new PointCacheMetrics(meters);

    @Test
    void redisFailureStillReturnsBalanceFromDatabaseAndCountsTheFailure() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Unavailable"));
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis, new ObjectMapper(), true, metrics);
        PointBalanceVO database = new PointBalanceVO(42);

        assertThat(cache.readBalance(7L, () -> database)).isSameAs(database);
        assertThat(counter("elm.cache.read.failures", "point-balance")).isEqualTo(1.0);
        assertThat(counter("elm.cache.hits", "point-balance")).isZero();
        assertThat(counter("elm.cache.misses", "point-balance")).isZero();
    }

    @Test
    void redisFailureStillReturnsTransactionsFromDatabaseAndCountsTheFailure() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Unavailable"));
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis, new ObjectMapper(), true, metrics);
        PageResult<PointTransactionVO> database = new PageResult<>(List.of(), 0L, 1, 10);

        assertThat(cache.readTransactions(7L, new PageQuery(), () -> database)).isSameAs(database);
        assertThat(counter("elm.cache.read.failures", "point-transactions")).isEqualTo(1.0);
        assertThat(counter("elm.cache.hits", "point-transactions")).isZero();
        assertThat(counter("elm.cache.misses", "point-transactions")).isZero();
    }

    /** 缓存键需要账户版本号，先让 mapper 返回一个已有账户。 */
    private static PointLedgerMapper versionedAccounts() {
        PointAccountRow account = new PointAccountRow();
        account.setId(10L);
        account.setCacheVersion("version");
        PointLedgerMapper accounts = mock(PointLedgerMapper.class);
        when(accounts.findCacheVersion(7L)).thenReturn(account);
        return accounts;
    }

    private double counter(String name, String cache) {
        Counter counter = meters.find(name).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }
}
