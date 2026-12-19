package elm.trade.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageResult;
import elm.trade.dto.OrderQuery;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderVO;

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

class OrderQueryCacheTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void listReadFallsBackToDatabaseWhenRedisIsUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        OrderQueryCache cache = new OrderQueryCache(redis, new ObjectMapper(), metrics(), false, true);
        PageResult<OrderVO> pageFromDatabase = new PageResult<>(List.of(), 0L, 1, 10);

        assertThat(cache.readList(1L, new OrderQuery(), () -> pageFromDatabase)).isSameAs(pageFromDatabase);
    }

    @Test
    void redisConnectionFailureFallsBackToDatabase() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        OrderQueryCache cache = new OrderQueryCache(redis, new ObjectMapper(), metrics(), true, true);
        OrderDetailVO detailFromDatabase = new OrderDetailVO();

        assertThat(cache.read(1L, 9L, () -> detailFromDatabase)).isSameAs(detailFromDatabase);
    }

    @Test
    void detailTtlIsJitteredWithinTwentySevenToThirtySeconds() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = values(redis);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        OrderQueryCache cache = new OrderQueryCache(redis, new ObjectMapper(), metrics(), true, true, new Random(7));
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);

        for (int i = 0; i < 20; i++) {
            cache.read(1L, (long) i, OrderDetailVO::new);
        }

        verify(values, times(20)).setIfAbsent(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl)
                .as("详情缓存 TTL 必须落在 27～30 秒")
                .isBetween(Duration.ofSeconds(27), Duration.ofSeconds(30)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }

    @Test
    void listTtlIsJitteredWithinTwentySevenToThirtySeconds() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = values(redis);
        when(values.get(OrderQueryCache.listVersionKey(1L))).thenReturn("version");
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        OrderQueryCache cache = new OrderQueryCache(redis, new ObjectMapper(), metrics(), true, true, new Random(7));
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);

        for (int i = 0; i < 20; i++) {
            cache.readList(1L, new OrderQuery(), () -> new PageResult<>(List.of(), 0L, 1, 10));
        }

        verify(values, times(20)).set(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl)
                .as("列表缓存 TTL 必须落在 27～30 秒")
                .isBetween(Duration.ofSeconds(27), Duration.ofSeconds(30)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }

    @Test
    void concurrentListMissesLoadTheDatabaseOnlyOnce() throws Exception {
        InMemoryRedis redis = new InMemoryRedis();
        redis.entries.put(OrderQueryCache.listVersionKey(1L), "version");
        OrderQueryCache cache = new OrderQueryCache(redis.template, JSON, metrics(), false, true);
        PageResult<OrderVO> databasePage = new PageResult<>(List.of(), 3L, 1, 10);
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<PageResult<OrderVO>> database = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            return databasePage;
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<PageResult<OrderVO>> first = pool.submit(() -> cache.readList(1L, new OrderQuery(), database));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();

            Future<PageResult<OrderVO>> second = pool.submit(() -> cache.readList(1L, new OrderQuery(), database));
            assertThat(redis.loadingObserved.await(5, TimeUnit.SECONDS))
                    .as("第二个请求应看到占位票并等待").isTrue();
            assertThat(databaseReads).as("等待期间只有第一个请求回源").hasValue(1);

            release.countDown();

            assertThat(first.get(5, TimeUnit.SECONDS)).isSameAs(databasePage);
            assertThat(second.get(5, TimeUnit.SECONDS).getTotal())
                    .as("第二个请求应复用第一个请求刚写入的结果")
                    .isEqualTo(3L);
            assertThat(databaseReads).as("同一 key 并发未命中只应回源一次").hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedListLoadClearsTheTicketAndLaterReadsAreNotBlocked() throws Exception {
        InMemoryRedis redis = new InMemoryRedis();
        redis.entries.put(OrderQueryCache.listVersionKey(1L), "version");
        OrderQueryCache cache = new OrderQueryCache(redis.template, JSON, metrics(), false, true);
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger databaseReads = new AtomicInteger();
        Supplier<PageResult<OrderVO>> failing = () -> {
            databaseReads.incrementAndGet();
            loading.countDown();
            await(release);
            throw new IllegalStateException("database down");
        };
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<PageResult<OrderVO>> first = pool.submit(() -> cache.readList(1L, new OrderQuery(), failing));
            assertThat(loading.await(5, TimeUnit.SECONDS)).as("第一个请求应已开始回源").isTrue();
            assertThat(redis.holdsLoadingTicket()).as("回源期间应持有占位票").isTrue();

            release.countDown();

            assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(IllegalStateException.class);
            assertThat(redis.holdsLoadingTicket()).as("回源失败后占位票必须立刻清除").isFalse();

            PageResult<OrderVO> databasePage = new PageResult<>(List.of(), 1L, 1, 10);
            assertThat(cache.readList(1L, new OrderQuery(), () -> {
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

    @SuppressWarnings("unchecked")
    private static ValueOperations<String, String> values(StringRedisTemplate redis) {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        return values;
    }

    private static OrderCacheMetrics metrics() {
        return new OrderCacheMetrics(new SimpleMeterRegistry());
    }
}
