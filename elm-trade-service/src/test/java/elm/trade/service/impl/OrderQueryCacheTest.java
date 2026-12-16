package elm.trade.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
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

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class OrderQueryCacheTest {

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
