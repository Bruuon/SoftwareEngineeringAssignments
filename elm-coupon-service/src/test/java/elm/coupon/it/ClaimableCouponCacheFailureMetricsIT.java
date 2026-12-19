package elm.coupon.it;

import static org.assertj.core.api.Assertions.assertThat;

import elm.coupon.constant.CouponType;
import elm.coupon.service.CouponTemplateService;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** Redis 不可达时，领券列表缓存的读失败和失效失败都要计数，而不是只写日志。 */
@Import(RedisAutoConfiguration.class)
@TestPropertySource(properties = {
    "elm.coupon.claimable-cache.enabled=true",
    "spring.redis.port=6399",
    "spring.redis.database=2"
})
class ClaimableCouponCacheFailureMetricsIT extends CouponDatabaseFixture {

    @Autowired private CouponTemplateService offers;
    @Autowired private MeterRegistry meters;

    @Test
    void failedReadsAreCounted() {
        template(CouponType.NO_THRESHOLD, 500, 0, 2);
        double readFailures = counter("elm.cache.read.failures", "claimable-coupons");

        assertThat(offers.listClaimable(3L)).hasSize(1);

        assertThat(counter("elm.cache.read.failures", "claimable-coupons") - readFailures)
                .as("领券列表缓存读失败应计数")
                .isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void failedInvalidationsAreCounted() {
        var template = template(CouponType.NO_THRESHOLD, 500, 0, 2);
        double invalidationFailures = total("elm.cache.invalidation.failures");

        offers.pause(template.getId());

        assertThat(total("elm.cache.invalidation.failures") - invalidationFailures)
                .as("领券列表缓存失效失败应计数")
                .isGreaterThanOrEqualTo(1.0);
    }

    private double counter(String name, String cache) {
        Counter counter = meters.find(name).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }

    private double total(String name) {
        return meters.getMeters().stream()
                .filter(meter -> name.equals(meter.getId().getName()))
                .filter(Counter.class::isInstance)
                .map(Counter.class::cast)
                .mapToDouble(Counter::count)
                .sum();
    }
}
