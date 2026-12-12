package elm.trade.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.trade.vo.OrderDetailVO;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

class OrderDetailCacheTest {

    @Test
    void redisConnectionFailureFallsBackToDatabase() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        OrderDetailCache cache = new OrderDetailCache(redis, new ObjectMapper(), true);
        OrderDetailVO detailFromDatabase = new OrderDetailVO();

        assertThat(cache.read(1L, 9L, () -> detailFromDatabase)).isSameAs(detailFromDatabase);
    }
}
