package elm.coupon.it;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.common.event.UserRegisteredEvent;
import elm.common.exception.BusinessException;
import elm.coupon.constant.CouponAction;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.constant.InflateMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.CouponOption;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import elm.coupon.service.impl.CouponRecallServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

class CouponIT extends CouponDatabaseFixture {

    private CouponTemplate fullReduction;

    @BeforeEach
    void seedTemplate() {
        fullReduction = template(CouponType.FULL_REDUCTION, 1200, 3000, 100);
    }

    @Test
    void claimPersistsOneCouponOneLogAndOneStockDeduction() {
        Coupon first = grants.claim(fullReduction.getId(), "first");
        Coupon replay = grants.claim(fullReduction.getId(), "first");

        assertEquals(first.getCode(), replay.getCode());
        assertEquals(1, coupons.selectCount(null));
        assertEquals(99, templates.selectById(fullReduction.getId()).getRemainingStock());
        assertEquals(CouponAction.GRANT, logs.selectOne(null).getAction());
        assertThrows(BusinessException.class, () -> grants.claim(fullReduction.getId(), "second"));
        assertEquals(1, logs.selectCount(null));
    }

    @Test
    void redeliveredRegistrationIssuesEachTemplateOnce() {
        CouponTemplate five = template(CouponType.NO_THRESHOLD, 500, 0, 100);
        listener.setTemplateIds(List.of(fullReduction.getId(), five.getId()));
        listener.onMessage(new UserRegisteredEvent(USER));
        listener.onMessage(new UserRegisteredEvent(USER));
        assertEquals(2, coupons.selectCount(null));
        assertEquals(2, logs.selectCount(null));
        assertEquals(99, templates.selectById(five.getId()).getRemainingStock());
    }

    @Test
    void evaluationFollowsCartTotalsAndExpiry() {
        Coupon coupon = grants.claim(fullReduction.getId(), "options");
        CouponOption under = usage.listOptions(cart(1980)).get(0);
        assertFalse(under.isUsable());
        assertEquals("还差 10.20 元可用", under.getReason());

        assertEquals(1200L, usage.evaluate(coupon.getCode(), cart(3530)).getDiscount());
        coupon = coupons.selectById(coupon.getId());
        coupon.setValidTo(LocalDateTime.now().minusMinutes(1));
        coupons.updateById(coupon);
        assertTrue(queries.listMine("unused").isEmpty());
        assertEquals(coupon.getCode(), queries.listMine("expired").get(0).getCode());
        assertEquals("红包已过期", usage.listOptions(cart(3530)).get(0).getReason());
    }

    @Test
    void useAndReleaseRecordOrderAndCostShares() {
        Coupon coupon = grants.claim(fullReduction.getId(), "order");
        String code = coupon.getCode();
        assertThrows(BusinessException.class, () -> usage.use(code, cart(1980), ORDER));
        assertEquals(CouponStatus.UNUSED, coupons.selectById(coupon.getId()).getStatus());
        assertEquals(1, logs.selectCount(null));

        assertEquals(1200, usage.use(code, cart(3530), ORDER));
        assertEquals(ORDER, coupons.selectById(coupon.getId()).getOrderId());
        CouponLog use =
                logs.selectOne(
                        new LambdaQueryWrapper<CouponLog>()
                                .eq(CouponLog::getAction, CouponAction.USE));
        assertEquals(500L, use.getMerchantShare());
        assertEquals(700L, use.getPlatformShare());
        assertEquals("ORDER:" + ORDER, use.getSource());
        assertThrows(BusinessException.class, () -> usage.use(code, cart(3530), ORDER + 1));

        usage.release(code, ORDER);
        Coupon restored = coupons.selectById(coupon.getId());
        assertEquals(CouponStatus.UNUSED, restored.getStatus());
        assertNull(restored.getOrderId());
        assertEquals(3, logs.selectCount(null));
    }

    @Test
    void freeDeliveryDiscountUsesTheDeliveryFee() {
        CouponTemplate free = template(CouponType.FREE_DELIVERY, 0, 2000, 10);
        Coupon coupon = grants.claim(free.getId(), "delivery");
        OrderSnapshot order = cart(3100);
        order.setDeliveryFee(300);
        assertEquals(
                Evaluation.Target.DELIVERY, usage.evaluate(coupon.getCode(), order).getTarget());
        assertEquals(300L, usage.use(coupon.getCode(), order, ORDER));
    }

    @Test
    void eachConfiguredInflationTaskCanBeCompletedOnce() {
        CouponTemplate task = template(CouponType.NO_THRESHOLD, 500, 0, 10);
        task.setInflatable(true);
        task.setInflateMode(InflateMode.TASK);
        task.setInflateTaskRules("{\"BROWSE_SHOPS\":200,\"SHARE\":300}");
        task.setInflateMax(2000L);
        task.setInflateTimes(5);
        task.setInflateValidHours(24);
        templates.updateById(task);
        String code = grants.claim(task.getId(), "task").getCode();
        assertEquals(
                new BigDecimal("7.00"), inflations.inflate(code, "t1", "BROWSE_SHOPS").getAfter());
        assertEquals(new BigDecimal("10.00"), inflations.inflate(code, "t2", "SHARE").getAfter());
        assertThrows(BusinessException.class, () -> inflations.inflate(code, "t3", "SHARE"));
    }

    @Test
    void recallChecksOrderHistoryAndDoesNotGrantTwice() {
        CouponTemplate replacement = template(CouponType.NO_THRESHOLD, 2000, 0, 100);
        ((CouponRecallServiceImpl) recall).setRecallTemplateId(replacement.getId());
        for (long userId : List.of(USER, USER + 1)) {
            Coupon issued =
                    grants.grantTo(
                            userId,
                            fullReduction.getId(),
                            "REGISTER:" + userId + ":" + fullReduction.getId(),
                            "REGISTER");
            Coupon persisted = coupons.selectById(issued.getId());
            persisted.setValidTo(LocalDateTime.now().minusDays(8));
            coupons.updateById(persisted);
        }
        when(activity.hasOrders(USER + 1)).thenReturn(true);
        assertEquals(1, recall.recallExpiredNewcomers());
        assertEquals(0, recall.recallExpiredNewcomers());
        List<Coupon> recalled =
                coupons.selectList(
                        new LambdaQueryWrapper<Coupon>()
                                .eq(Coupon::getTemplateId, replacement.getId()));
        assertEquals(1, recalled.size());
        assertEquals(USER, recalled.get(0).getUserId());
    }
}
