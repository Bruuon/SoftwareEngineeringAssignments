package elm.coupon.it;

import static org.assertj.core.api.Assertions.assertThat;

import elm.coupon.constant.CouponType;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.ClaimableCouponTemplateVO;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

@EnabledIf(
        value = "localRedisAvailable",
        disabledReason = "未检测到本地 Redis（默认 127.0.0.1:6379），跳过领券中心缓存集成测试")
@Import(RedisAutoConfiguration.class)
@TestPropertySource(properties = {
    "elm.coupon.claimable-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT:6379}",
    "spring.redis.database=2"
})
class ClaimableCouponCacheIT extends CouponDatabaseFixture {

    @Autowired private StringRedisTemplate redis;
    @Autowired private MeterRegistry meters;

    /** 缓存集成测试只在检测到本地 Redis 时执行；可用 ORDER_CACHE_TEST_REDIS_PORT 覆盖默认端口。 */
    static boolean localRedisAvailable() {
        String configured = System.getProperty("ORDER_CACHE_TEST_REDIS_PORT");
        if (configured == null) {
            configured = System.getenv("ORDER_CACHE_TEST_REDIS_PORT");
        }
        int port = configured == null || configured.isBlank() ? 6379 : Integer.parseInt(configured);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 300);
            return true;
        } catch (IOException unavailable) {
            return false;
        }
    }

    @BeforeEach
    @AfterEach
    void clearCacheVersion() {
        redis.delete("coupon:claimable:v1");
    }

    @Autowired private CouponTemplateService offers;

    @Test
    void repeatedShopReadUsesCachedTemplateData() {
        var template = template(CouponType.NO_THRESHOLD, 500, 0, 2);
        double hitsBefore = counter("elm.cache.hits", "claimable-coupons");
        double missesBefore = counter("elm.cache.misses", "claimable-coupons");

        assertThat(offers.listClaimable(3L)).extracting(ClaimableCouponTemplateVO::getName)
                .containsExactly("测试红包");

        template.setName("数据库中的新名称");
        templates.updateById(template);

        assertThat(offers.listClaimable(3L)).extracting(ClaimableCouponTemplateVO::getName)
                .containsExactly("测试红包");

        assertThat(counter("elm.cache.hits", "claimable-coupons") - hitsBefore)
                .as("相同的第二次领券列表查询应命中缓存")
                .isEqualTo(1.0);
        assertThat(counter("elm.cache.misses", "claimable-coupons") - missesBefore)
                .as("第一次领券列表查询应未命中缓存")
                .isEqualTo(1.0);
    }

    @Test
    void shopScopeAndPersonalClaimCountsStayIsolatedAcrossRefreshes() {
        var platform = template(CouponType.NO_THRESHOLD, 500, 0, 2);
        var exclusive = template(CouponType.NO_THRESHOLD, 300, 0, 2);
        exclusive.setShopId(3L);
        templates.updateById(exclusive);

        assertThat(offers.listClaimable(3L)).extracting(ClaimableCouponTemplateVO::getId)
                .containsExactly(exclusive.getId(), platform.getId());
        assertThat(offers.listClaimable(4L)).extracting(ClaimableCouponTemplateVO::getId)
                .containsExactly(platform.getId());

        grants.claim(platform.getId(), "claimable-cache-first");
        var own = offers.listClaimable(4L).get(0);
        assertThat(own.getRemainingStock()).isEqualTo(1);
        assertThat(own.getClaimedCount()).isEqualTo(1);
        assertThat(own.getClaimable()).isFalse();

        login(USER + 1);
        var other = offers.listClaimable(4L).get(0);
        assertThat(other.getClaimedCount()).isZero();
        assertThat(other.getClaimable()).isTrue();

        grants.claim(platform.getId(), "claimable-cache-second");
        var soldOut = offers.listClaimable(3L).get(1);
        assertThat(soldOut.getRemainingStock()).isZero();
        assertThat(soldOut.getClaimable()).isFalse();
    }

    @Test
    void pauseAndReactivationRefreshAnAlreadyReadScope() {
        var template = template(CouponType.NO_THRESHOLD, 500, 0, 2);
        assertThat(offers.listClaimable(3L)).hasSize(1);
        offers.pause(template.getId());
        assertThat(offers.listClaimable(3L)).isEmpty();
        offers.activate(template.getId());
        assertThat(offers.listClaimable(3L)).hasSize(1);
    }

    private double counter(String name, String cache) {
        Counter counter = meters.find(name).tag("cache", cache).counter();
        return counter == null ? 0 : counter.count();
    }
}
