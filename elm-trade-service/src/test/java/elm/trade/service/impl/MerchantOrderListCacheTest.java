package elm.trade.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageResult;
import elm.trade.dto.OrderQuery;
import elm.trade.vo.OrderVO;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import java.time.Duration;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** 商家订单列表缓存的 TTL 抖动。 */
class MerchantOrderListCacheTest {

    @Test
    void ttlIsJitteredWithinTwentySevenToThirtySeconds() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(MerchantOrderListCache.versionKey(2L))).thenReturn("version");
        MerchantOrderListCache cache = new MerchantOrderListCache(redis, new ObjectMapper(), metrics(), true,
                new Random(7));
        ArgumentCaptor<Duration> ttls = ArgumentCaptor.forClass(Duration.class);

        for (int i = 0; i < 20; i++) {
            cache.readList(2L, new OrderQuery(), () -> new PageResult<>(List.of(), 0L, 1, 10));
        }

        verify(values, times(20)).set(anyString(), anyString(), ttls.capture());
        assertThat(ttls.getAllValues()).allSatisfy(ttl -> assertThat(ttl)
                .as("商家列表缓存 TTL 必须落在 27～30 秒")
                .isBetween(Duration.ofSeconds(27), Duration.ofSeconds(30)));
        assertThat(ttls.getAllValues().stream().distinct().count())
                .as("抖动应让不同次生成的 TTL 不完全相同")
                .isGreaterThan(1);
    }

    private static OrderCacheMetrics metrics() {
        return new OrderCacheMetrics(new SimpleMeterRegistry());
    }
}
