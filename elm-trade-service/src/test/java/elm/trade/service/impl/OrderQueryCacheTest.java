package elm.trade.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageResult;
import elm.trade.dto.OrderQuery;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderVO;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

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

    private static OrderCacheMetrics metrics() {
        return new OrderCacheMetrics(new SimpleMeterRegistry());
    }
}
