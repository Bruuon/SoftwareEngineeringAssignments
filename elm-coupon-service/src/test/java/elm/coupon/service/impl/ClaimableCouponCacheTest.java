package elm.coupon.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.coupon.entity.CouponTemplate;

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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class ClaimableCouponCacheTest {

    private static final String VERSION_KEY = "coupon:claimable:v1";

    @Test
    void returnsDatabaseTemplatesWhenRedisIsUnavailable() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Unavailable"));
        var beans = new StaticListableBeanFactory();
        beans.addBean("redis", redis);
        var cache = new ClaimableCouponCache(beans.getBeanProvider(StringRedisTemplate.class), true);
        var database = List.of(new CouponTemplate());

        assertThat(cache.read(3L, () -> database)).isSameAs(database);
    }

    @Test
    void concurrentMissesLoadTheClaimableListOnlyOnce() throws Exception {
        var redis = new InMemoryRedis();
        redis.entries.put(VERSION_KEY, "version");
        var cache = new ClaimableCouponCache(provider(redis.template), true,
                new ClaimableCouponCacheMetrics(new SimpleMeterRegistry()), new Random());
        var database = List.of(new CouponTemplate());
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<List<CouponTemplate>> load = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            return database;
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<List<CouponTemplate>> first = pool.submit(() -> cache.read(3L, load));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();

            Future<List<CouponTemplate>> second = pool.submit(() -> cache.read(3L, load));
            assertThat(redis.loadingObserved.await(5, TimeUnit.SECONDS))
                    .as("第二个请求应看到占位票并等待").isTrue();
            assertThat(databaseReads).as("等待期间只有第一个请求回源").hasValue(1);

            release.countDown();

            assertThat(first.get(5, TimeUnit.SECONDS)).isSameAs(database);
            assertThat(second.get(5, TimeUnit.SECONDS))
                    .as("第二个请求应复用第一个请求刚写入的列表")
                    .hasSize(1);
            assertThat(databaseReads).as("同一 key 并发未命中只应回源一次").hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedLoadClearsTheTicketAndLaterReadsAreNotBlocked() throws Exception {
        var redis = new InMemoryRedis();
        redis.entries.put(VERSION_KEY, "version");
        var cache = new ClaimableCouponCache(provider(redis.template), true,
                new ClaimableCouponCacheMetrics(new SimpleMeterRegistry()), new Random());
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<List<CouponTemplate>> failing = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            throw new IllegalStateException("database down");
        };
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<List<CouponTemplate>> first = pool.submit(() -> cache.read(3L, failing));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();
            assertThat(redis.holdsLoadingTicket()).as("回源期间应持有占位票").isTrue();

            release.countDown();

            assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(IllegalStateException.class);
            assertThat(redis.holdsLoadingTicket()).as("回源失败后占位票必须立刻清除").isFalse();

            var database = List.of(new CouponTemplate());
            assertThat(cache.read(3L, () -> {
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

    private static ObjectProvider<StringRedisTemplate> provider(StringRedisTemplate redis) {
        var beans = new StaticListableBeanFactory();
        beans.addBean("redis", redis);
        return beans.getBeanProvider(StringRedisTemplate.class);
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

    /** 领券列表基线 TTL 是 15 秒，10% 抖动后落在 13.5～15 秒。 */
    @Test
    void ttlIsJitteredWithinTenPercentOfFifteenSeconds() {
        var redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(VERSION_KEY)).thenReturn("version");
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        var beans = new StaticListableBeanFactory();
        beans.addBean("redis", redis);
        var cache = new ClaimableCouponCache(beans.getBeanProvider(StringRedisTemplate.class), true,
                new ClaimableCouponCacheMetrics(new SimpleMeterRegistry()), new Random(7));
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);

        for (int i = 0; i < 20; i++) {
            cache.read(3L, List::of);
        }

        verify(values, times(20)).set(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl).isBetween(
                Duration.ofMillis(13_500), Duration.ofSeconds(15)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }
}
