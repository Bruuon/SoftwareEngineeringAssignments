package elm.point.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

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

    @Test
    void balanceTtlIsJitteredWithinTwentySevenToThirtySeconds() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = values(redis);
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis, new ObjectMapper(), true, metrics,
                new Random(7));
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        for (int i = 0; i < 20; i++) {
            cache.readBalance(7L, () -> new PointBalanceVO(42));
        }

        verify(values, times(20)).set(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl)
                .as("积分余额缓存 TTL 必须落在 27～30 秒")
                .isBetween(Duration.ofSeconds(27), Duration.ofSeconds(30)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }

    @Test
    void transactionTtlIsJitteredWithinTwentySevenToThirtySeconds() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = values(redis);
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis, new ObjectMapper(), true, metrics,
                new Random(7));
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        for (int i = 0; i < 20; i++) {
            cache.readTransactions(7L, new PageQuery(), () -> new PageResult<>(List.of(), 0L, 1, 10));
        }

        verify(values, times(20)).set(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl)
                .as("积分流水缓存 TTL 必须落在 27～30 秒")
                .isBetween(Duration.ofSeconds(27), Duration.ofSeconds(30)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }

    @Test
    void concurrentBalanceMissesLoadTheBalanceOnlyOnce() throws Exception {
        InMemoryRedis redis = new InMemoryRedis();
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis.template, new ObjectMapper(), true,
                metrics);
        PointBalanceVO database = new PointBalanceVO(42);
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<PointBalanceVO> load = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            return database;
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<PointBalanceVO> first = pool.submit(() -> cache.readBalance(7L, load));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();

            Future<PointBalanceVO> second = pool.submit(() -> cache.readBalance(7L, load));
            assertThat(redis.loadingObserved.await(5, TimeUnit.SECONDS))
                    .as("第二个请求应看到占位票并等待").isTrue();
            assertThat(databaseReads).as("等待期间只有第一个请求回源").hasValue(1);

            release.countDown();

            assertThat(first.get(5, TimeUnit.SECONDS)).isSameAs(database);
            assertThat(second.get(5, TimeUnit.SECONDS).availablePoints())
                    .as("第二个请求应复用第一个请求刚写入的余额")
                    .isEqualTo(42L);
            assertThat(databaseReads).as("同一 key 并发未命中只应回源一次").hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedBalanceLoadClearsTheTicketAndLaterReadsAreNotBlocked() throws Exception {
        InMemoryRedis redis = new InMemoryRedis();
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis.template, new ObjectMapper(), true,
                metrics);
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<PointBalanceVO> failing = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            throw new IllegalStateException("database down");
        };
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<PointBalanceVO> first = pool.submit(() -> cache.readBalance(7L, failing));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();
            assertThat(redis.holdsLoadingTicket()).as("回源期间应持有占位票").isTrue();

            release.countDown();

            assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(IllegalStateException.class);
            assertThat(redis.holdsLoadingTicket()).as("回源失败后占位票必须立刻清除").isFalse();

            PointBalanceVO database = new PointBalanceVO(42);
            assertThat(cache.readBalance(7L, () -> {
                databaseReads.incrementAndGet();
                return database;
            }))
                    .as("占位票清除后下一次读应能正常回源，而不是被永久挡住")
                    .isSameAs(database);
            assertThat(databaseReads).hasValue(2);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentTransactionMissesLoadThePageOnlyOnce() throws Exception {
        InMemoryRedis redis = new InMemoryRedis();
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis.template, new ObjectMapper(), true,
                metrics);
        PageResult<PointTransactionVO> database = new PageResult<>(List.of(), 7L, 1, 10);
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<PageResult<PointTransactionVO>> load = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            return database;
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<PageResult<PointTransactionVO>> first =
                    pool.submit(() -> cache.readTransactions(7L, new PageQuery(), load));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();

            Future<PageResult<PointTransactionVO>> second =
                    pool.submit(() -> cache.readTransactions(7L, new PageQuery(), load));
            assertThat(redis.loadingObserved.await(5, TimeUnit.SECONDS))
                    .as("第二个请求应看到占位票并等待").isTrue();
            assertThat(databaseReads).as("等待期间只有第一个请求回源").hasValue(1);

            release.countDown();

            assertThat(first.get(5, TimeUnit.SECONDS)).isSameAs(database);
            assertThat(second.get(5, TimeUnit.SECONDS).getTotal())
                    .as("第二个请求应复用第一个请求刚写入的分页结果")
                    .isEqualTo(7L);
            assertThat(databaseReads).as("同一 key 并发未命中只应回源一次").hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedTransactionLoadClearsTheTicketAndLaterReadsAreNotBlocked() throws Exception {
        InMemoryRedis redis = new InMemoryRedis();
        PointQueryCache cache = new PointQueryCache(versionedAccounts(), redis.template, new ObjectMapper(), true,
                metrics);
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<PageResult<PointTransactionVO>> failing = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            throw new IllegalStateException("database down");
        };
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<PageResult<PointTransactionVO>> first =
                    pool.submit(() -> cache.readTransactions(7L, new PageQuery(), failing));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();
            assertThat(redis.holdsLoadingTicket()).as("回源期间应持有占位票").isTrue();

            release.countDown();

            assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(IllegalStateException.class);
            assertThat(redis.holdsLoadingTicket()).as("回源失败后占位票必须立刻清除").isFalse();

            PageResult<PointTransactionVO> database = new PageResult<>(List.of(), 1L, 1, 10);
            assertThat(cache.readTransactions(7L, new PageQuery(), () -> {
                databaseReads.incrementAndGet();
                return database;
            }).getTotal())
                    .as("占位票清除后下一次读应能正常回源，而不是被永久挡住")
                    .isEqualTo(1L);
            assertThat(databaseReads).hasValue(2);
        } finally {
            pool.shutdownNow();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("等待闩锁超时");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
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

    @SuppressWarnings("unchecked")
    private static ValueOperations<String, String> values(StringRedisTemplate redis) {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        return values;
    }

    private double counter(String name, String cache) {
        Counter counter = meters.find(name).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }
}
