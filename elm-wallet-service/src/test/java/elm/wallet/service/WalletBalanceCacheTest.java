package elm.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.wallet.entity.WalletAccount;
import elm.wallet.mapper.WalletAccountMapper;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** 余额缓存的键、TTL、命中计数，以及 Redis 不可用或缓存开关关闭时的回源行为。 */
class WalletBalanceCacheTest {

    private static final String KEY = "wallet:balance:v1:10:version";
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final WalletCacheMetrics metrics = new WalletCacheMetrics(meters);

    @Test
    void firstReadLoadsDatabaseAndCachesTheVersionedKeyForThirtySeconds() throws Exception {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(versionedWallet());
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = values(redis);
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis, JSON, true, metrics);
        WalletQuery.Balance database = balance("10.00");
        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        assertThat(cache.read(7, "CUSTOMER", () -> database)).isEqualTo(database);

        verify(values).set(eq(KEY), eq(JSON.writeValueAsString(database)), ttl.capture());
        assertThat(ttl.getValue()).as("余额缓存 TTL 必须落在 27～30 秒").isBetween(
                Duration.ofSeconds(27), Duration.ofSeconds(30));
        assertThat(counter("elm.cache.misses")).as("首次余额查询应记未命中").isEqualTo(1.0);
        assertThat(counter("elm.cache.hits")).isZero();
    }

    @Test
    void ttlIsJitteredAcrossWrites() throws Exception {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(versionedWallet());
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = values(redis);
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis, JSON, true, metrics, new Random(7));
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        for (int i = 0; i < 20; i++) {
            cache.read(7, "CUSTOMER", () -> balance("10.00"));
        }

        verify(values, times(20)).set(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl).isBetween(
                Duration.ofSeconds(27), Duration.ofSeconds(30)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }

    @Test
    void cachedReadSkipsDatabaseAndCountsTheHit() throws Exception {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(versionedWallet());
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = values(redis);
        WalletQuery.Balance cached = balance("42.00");
        when(values.get(KEY)).thenReturn(JSON.writeValueAsString(cached));
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis, JSON, true, metrics);
        AtomicInteger databaseReads = new AtomicInteger();

        assertThat(
                        cache.read(
                                7,
                                "CUSTOMER",
                                () -> {
                                    databaseReads.incrementAndGet();
                                    return balance("10.00");
                                }))
                .as("缓存命中时应返回缓存里的余额")
                .isEqualTo(cached);

        assertThat(databaseReads).as("缓存命中时不应回源数据库").hasValue(0);
        assertThat(counter("elm.cache.hits")).isEqualTo(1.0);
        assertThat(counter("elm.cache.misses")).isZero();
    }

    @Test
    void walletWithoutVersionReadsDatabaseWithoutTouchingRedis() {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(null);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis, JSON, true, metrics);
        WalletQuery.Balance database = balance("10.00");

        assertThat(cache.read(7, "CUSTOMER", () -> database)).isSameAs(database);
        verifyNoInteractions(redis);
        assertThat(counter("elm.cache.hits")).isZero();
        assertThat(counter("elm.cache.misses")).isZero();
    }

    @Test
    void redisConnectionFailureReturnsDatabaseBalanceAndCountsTheFailure() {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(versionedWallet());
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Unavailable"));
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis, JSON, true, metrics);
        WalletQuery.Balance database = balance("10.00");

        assertThat(cache.read(7, "CUSTOMER", () -> database)).isSameAs(database);
        assertThat(counter("elm.cache.read.failures")).as("余额缓存读失败应计数").isEqualTo(1.0);
        assertThat(counter("elm.cache.hits")).isZero();
        assertThat(counter("elm.cache.misses")).isZero();
    }

    @Test
    void disabledCacheReadsDatabaseWithoutTouchingRedis() {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis, JSON, false, metrics);
        WalletQuery.Balance database = balance("10.00");

        assertThat(cache.read(7, "CUSTOMER", () -> database)).isSameAs(database);
        verifyNoInteractions(redis);
        assertThat(counter("elm.cache.hits")).isZero();
        assertThat(counter("elm.cache.misses")).isZero();
        assertThat(counter("elm.cache.read.failures")).isZero();
    }

    @Test
    void concurrentMissesLoadTheBalanceOnlyOnce() throws Exception {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(versionedWallet());
        InMemoryRedis redis = new InMemoryRedis();
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis.template, JSON, true, metrics);
        WalletQuery.Balance database = balance("10.00");
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<WalletQuery.Balance> load = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            return database;
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<WalletQuery.Balance> first = pool.submit(() -> cache.read(7, "CUSTOMER", load));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();

            Future<WalletQuery.Balance> second = pool.submit(() -> cache.read(7, "CUSTOMER", load));
            assertThat(redis.loadingObserved.await(5, TimeUnit.SECONDS))
                    .as("第二个请求应看到占位票并等待").isTrue();
            assertThat(databaseReads).as("等待期间只有第一个请求回源").hasValue(1);

            release.countDown();

            assertThat(first.get(5, TimeUnit.SECONDS)).isSameAs(database);
            assertThat(second.get(5, TimeUnit.SECONDS).principalBalance())
                    .as("第二个请求应复用第一个请求刚写入的余额")
                    .isEqualByComparingTo("10.00");
            assertThat(databaseReads).as("同一 key 并发未命中只应回源一次").hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedLoadClearsTheTicketAndLaterReadsAreNotBlocked() throws Exception {
        WalletAccountMapper accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(versionedWallet());
        InMemoryRedis redis = new InMemoryRedis();
        WalletBalanceCache cache = new WalletBalanceCache(accounts, redis.template, JSON, true, metrics);
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<WalletQuery.Balance> failing = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            throw new IllegalStateException("database down");
        };
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<WalletQuery.Balance> first = pool.submit(() -> cache.read(7, "CUSTOMER", failing));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();
            assertThat(redis.holdsLoadingTicket()).as("回源期间应持有占位票").isTrue();

            release.countDown();

            assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(IllegalStateException.class);
            assertThat(redis.holdsLoadingTicket()).as("回源失败后占位票必须立刻清除").isFalse();

            WalletQuery.Balance database = balance("10.00");
            assertThat(cache.read(7, "CUSTOMER", () -> {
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

    private static WalletAccount versionedWallet() {
        WalletAccount wallet = new WalletAccount();
        wallet.setId(10L);
        wallet.setLedgerVersion("version");
        return wallet;
    }

    @SuppressWarnings("unchecked")
    private static ValueOperations<String, String> values(StringRedisTemplate redis) {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        return values;
    }

    private static WalletQuery.Balance balance(String principal) {
        return new WalletQuery.Balance(
                10L,
                7L,
                "CUSTOMER",
                false,
                new BigDecimal(principal),
                new BigDecimal("5.00"),
                new BigDecimal(principal).add(new BigDecimal("5.00")),
                BigDecimal.ZERO,
                new BigDecimal("500.00"),
                new BigDecimal("500.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                LocalDate.of(2026, 12, 23));
    }

    private double counter(String name) {
        Counter counter = meters.find(name).tag("cache", "wallet-balance").counter();
        return counter == null ? 0 : counter.count();
    }
}
