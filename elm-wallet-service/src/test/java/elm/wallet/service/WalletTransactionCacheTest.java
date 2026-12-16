package elm.wallet.service;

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
import elm.wallet.entity.WalletAccount;
import elm.wallet.mapper.WalletAccountMapper;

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
import java.util.function.LongFunction;
import java.util.function.LongSupplier;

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
    void concurrentMissesLoadThePageOnlyOnce() throws Exception {
        var accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(wallet());
        var redis = new InMemoryRedis();
        var cache = new WalletTransactionCache(accounts, redis.template, new ObjectMapper(), true,
                new WalletCacheMetrics(new SimpleMeterRegistry()));
        var databasePage = new PageResult<WalletQuery.Entry>(List.of(), 6L, 1, 10);
        var ensureWallet = (LongSupplier) () -> {
            throw new AssertionError("已有钱包时不应建户");
        };
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        LongFunction<PageResult<WalletQuery.Entry>> database = id -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            return databasePage;
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<PageResult<WalletQuery.Entry>> first = pool.submit(
                    () -> cache.read(7, "CUSTOMER", new PageQuery(), "", ensureWallet, database));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();

            Future<PageResult<WalletQuery.Entry>> second = pool.submit(
                    () -> cache.read(7, "CUSTOMER", new PageQuery(), "", ensureWallet, database));
            assertThat(redis.loadingObserved.await(5, TimeUnit.SECONDS))
                    .as("第二个请求应看到占位票并等待").isTrue();
            assertThat(databaseReads).as("等待期间只有第一个请求回源").hasValue(1);

            release.countDown();

            assertThat(first.get(5, TimeUnit.SECONDS)).isSameAs(databasePage);
            assertThat(second.get(5, TimeUnit.SECONDS).getTotal())
                    .as("第二个请求应复用第一个请求刚写入的分页结果")
                    .isEqualTo(6L);
            assertThat(databaseReads).as("同一 key 并发未命中只应回源一次").hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedLoadClearsTheTicketAndLaterReadsAreNotBlocked() throws Exception {
        var accounts = mock(WalletAccountMapper.class);
        when(accounts.findLedgerVersion(7, "CUSTOMER")).thenReturn(wallet());
        var redis = new InMemoryRedis();
        var cache = new WalletTransactionCache(accounts, redis.template, new ObjectMapper(), true,
                new WalletCacheMetrics(new SimpleMeterRegistry()));
        var ensureWallet = (LongSupplier) () -> {
            throw new AssertionError("已有钱包时不应建户");
        };
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        LongFunction<PageResult<WalletQuery.Entry>> failing = id -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            throw new IllegalStateException("database down");
        };
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<PageResult<WalletQuery.Entry>> first = pool.submit(
                    () -> cache.read(7, "CUSTOMER", new PageQuery(), "", ensureWallet, failing));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();
            assertThat(redis.holdsLoadingTicket()).as("回源期间应持有占位票").isTrue();

            release.countDown();

            assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(IllegalStateException.class);
            assertThat(redis.holdsLoadingTicket()).as("回源失败后占位票必须立刻清除").isFalse();

            var databasePage = new PageResult<WalletQuery.Entry>(List.of(), 1L, 1, 10);
            assertThat(cache.read(7, "CUSTOMER", new PageQuery(), "", ensureWallet, id -> {
                databaseReads.incrementAndGet();
                return databasePage;
            }).getTotal())
                    .as("占位票清除后下一次读应能正常回源，而不是被永久挡住")
                    .isEqualTo(1L);
            assertThat(databaseReads).hasValue(2);
        } finally {
            pool.shutdownNow();
        }
    }

    private static WalletAccount wallet() {
        var wallet = new WalletAccount();
        wallet.setId(10L);
        wallet.setLedgerVersion("version");
        return wallet;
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
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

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
