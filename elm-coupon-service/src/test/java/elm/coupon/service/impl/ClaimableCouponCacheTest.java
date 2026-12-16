package elm.coupon.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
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

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

    /** 领券列表基线 TTL 是 15 秒，10% 抖动后落在 13.5～15 秒。 */
    @Test
    void ttlIsJitteredWithinTenPercentOfFifteenSeconds() {
        var redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(VERSION_KEY)).thenReturn("version");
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
