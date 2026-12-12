package elm.coupon.it;

import static org.assertj.core.api.Assertions.assertThat;

import elm.coupon.constant.CouponType;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.ClaimableCouponTemplateVO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

@EnabledIfEnvironmentVariable(named = "ORDER_CACHE_TEST_REDIS_PORT", matches = "[0-9]+")
@Import(RedisAutoConfiguration.class)
@TestPropertySource(properties = {
    "elm.coupon.claimable-cache.enabled=true",
    "spring.redis.port=${ORDER_CACHE_TEST_REDIS_PORT}",
    "spring.redis.database=2"
})
class ClaimableCouponCacheIT extends CouponDatabaseFixture {

    @Autowired private StringRedisTemplate redis;

    @BeforeEach
    @AfterEach
    void clearCacheVersion() {
        redis.delete("coupon:claimable:v1");
    }

    @Autowired private CouponTemplateService offers;

    @Test
    void repeatedShopReadUsesCachedTemplateData() {
        var template = template(CouponType.NO_THRESHOLD, 500, 0, 2);
        assertThat(offers.listClaimable(3L)).extracting(ClaimableCouponTemplateVO::getName)
                .containsExactly("测试红包");

        template.setName("数据库中的新名称");
        templates.updateById(template);

        assertThat(offers.listClaimable(3L)).extracting(ClaimableCouponTemplateVO::getName)
                .containsExactly("测试红包");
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
}
