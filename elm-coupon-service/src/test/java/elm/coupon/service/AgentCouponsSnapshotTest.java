package elm.coupon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.coupon.vo.ClaimableCouponTemplateVO;
import elm.coupon.vo.CouponVO;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

class AgentCouponsSnapshotTest {
    @Test
    void convertsTemplateCentsAndPreservesOwnedCouponYuan() {
        var coupons = mock(CouponQueryService.class);
        var templates = mock(CouponTemplateService.class);
        var mine = new CouponVO();
        mine.setCode("MY-CODE");
        mine.setType(3);
        mine.setTemplateName("八折");
        mine.setDiscountRate(80);
        mine.setMaxDiscount(new BigDecimal("9"));
        mine.setThreshold(new BigDecimal("35"));
        mine.setShopId(42L);
        mine.setInflatable(false);
        var other = new CouponVO();
        other.setShopId(99L);
        var offer = new ClaimableCouponTemplateVO();
        offer.setId(17L);
        offer.setType(2);
        offer.setName("满 20 减 6.50");
        offer.setFaceValue(650L);
        offer.setThreshold(2000L);
        offer.setClaimedCount(0);
        offer.setClaimable(true);
        when(coupons.listMine("unused")).thenReturn(List.of(mine, other));
        when(templates.listClaimable(42L)).thenReturn(List.of(offer));
        var snapshot = new AgentCouponsSnapshot(coupons, templates, Clock.systemUTC());
        var result = snapshot.read(42L);
        assertEquals(1, result.required("owned").size());
        assertEquals("DISCOUNT", result.at("/owned/0/kind").asText());
        assertEquals(0.80, result.at("/owned/0/rate").asDouble());
        assertEquals(35, result.at("/owned/0/threshold").asInt());
        assertEquals(6.50, result.at("/claimable/0/amount").asDouble());
        assertEquals(20, result.at("/claimable/0/threshold").asInt());
        assertEquals(17, result.at("/claimable/0/templateId").asInt());
    }
}
