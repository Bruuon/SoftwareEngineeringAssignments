package elm.coupon.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import elm.coupon.entity.CouponTemplate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

class ClaimableCouponCacheTest {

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
}
