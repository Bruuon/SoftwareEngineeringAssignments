package elm.coupon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.common.exception.BusinessException;
import elm.coupon.constant.CouponStatus;
import elm.coupon.entity.Coupon;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.port.CustomerActivityPort;
import elm.coupon.service.impl.CouponRecallServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** CR-6 过期召回。 候选人：新人红包（requestId 以 REGISTER: 开头）全部过期满 N 天、没下过单、没被召回过。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("过期召回 CouponRecallService")
class CouponRecallServiceImplTest {

    private static final long RECALL_TEMPLATE = 30L;
    private static final long USER_A = 7L;
    private static final long USER_B = 8L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 20, 3, 0);

    @Mock private CouponMapper couponMapper;

    @Mock private CouponGrantService grantService;

    @Mock private CustomerActivityPort customerActivity;

    private CouponRecallServiceImpl recallService;

    private final List<Coupon> allCoupons = new ArrayList<>();

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Coupon.class);
    }

    @BeforeEach
    void setUp() {
        Clock clock =
                Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        recallService =
                new CouponRecallServiceImpl(couponMapper, grantService, customerActivity, clock);
        recallService.setRecallTemplateId(RECALL_TEMPLATE);
        recallService.setDaysAfterExpiry(7);

        when(couponMapper.selectList(any())).thenReturn(allCoupons);
        when(customerActivity.hasOrders(anyLong())).thenReturn(false);
    }

    @Test
    @DisplayName("新人券全部过期满 7 天且未下单：补发回归红包，幂等键为 RECALL:{userId}")
    void recall_grantsToEligibleUser() {
        newcomerPack(USER_A, NOW.minusDays(8));

        int recalled = recallService.recallExpiredNewcomers();

        assertEquals(1, recalled);
        verify(grantService).grantTo(USER_A, RECALL_TEMPLATE, "RECALL:7", "RECALL");
    }

    @Test
    @DisplayName("下过单的顾客不召回")
    void recall_skipsUserWhoOrdered() {
        newcomerPack(USER_A, NOW.minusDays(8));
        when(customerActivity.hasOrders(USER_A)).thenReturn(true);

        assertEquals(0, recallService.recallExpiredNewcomers());
        verify(grantService, never()).grantTo(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("过期不满 7 天：还在观察期，不召回")
    void recall_skipsWithinGracePeriod() {
        newcomerPack(USER_A, NOW.minusDays(3));

        assertEquals(0, recallService.recallExpiredNewcomers());
        verify(grantService, never()).grantTo(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("恰好满 7 天即召回（边界）")
    void recall_grantsAtExactlySevenDays() {
        newcomerPack(USER_A, NOW.minusDays(7));

        assertEquals(1, recallService.recallExpiredNewcomers());
    }

    @Test
    @DisplayName("新人券里还有一张没过期：不召回")
    void recall_skipsWhenAnyNewcomerCouponStillValid() {
        newcomerPack(USER_A, NOW.minusDays(8));
        allCoupons.add(coupon(USER_A, "REGISTER:7:13", CouponStatus.UNUSED, NOW.plusDays(1)));

        assertEquals(0, recallService.recallExpiredNewcomers());
        verify(grantService, never()).grantTo(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("已经召回过的不再召回")
    void recall_skipsAlreadyRecalled() {
        newcomerPack(USER_A, NOW.minusDays(8));
        allCoupons.add(coupon(USER_A, "RECALL:7", CouponStatus.UNUSED, NOW.plusDays(1)));

        assertEquals(0, recallService.recallExpiredNewcomers());
        verify(grantService, never()).grantTo(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("某人发放失败不影响其他人，且不计入召回数")
    void recall_continuesWhenOneGrantFails() {
        newcomerPack(USER_A, NOW.minusDays(8));
        newcomerPack(USER_B, NOW.minusDays(9));
        doThrow(new BusinessException("已抢完"))
                .when(grantService)
                .grantTo(eq(USER_A), anyLong(), anyString(), anyString());

        assertEquals(1, recallService.recallExpiredNewcomers());
        verify(grantService).grantTo(eq(USER_B), eq(RECALL_TEMPLATE), eq("RECALL:8"), eq("RECALL"));
    }

    @Test
    @DisplayName("没配置回归模板时什么都不做")
    void recall_doesNothingWhenNotConfigured() {
        recallService.setRecallTemplateId(null);
        newcomerPack(USER_A, NOW.minusDays(8));

        assertEquals(0, recallService.recallExpiredNewcomers());
        verify(couponMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("宽限天数可配置：配 3 天，过期 4 天即召回")
    void recall_respectsConfiguredGraceDays() {
        recallService.setDaysAfterExpiry(3);
        newcomerPack(USER_A, NOW.minusDays(4));

        assertEquals(1, recallService.recallExpiredNewcomers());
    }

    // ---------------- 夹具 ----------------

    /** 三张新人券，validTo 相同 */
    private void newcomerPack(long userId, LocalDateTime validTo) {
        allCoupons.addAll(
                Arrays.asList(
                        coupon(userId, "REGISTER:" + userId + ":10", CouponStatus.UNUSED, validTo),
                        coupon(userId, "REGISTER:" + userId + ":11", CouponStatus.UNUSED, validTo),
                        coupon(
                                userId,
                                "REGISTER:" + userId + ":12",
                                CouponStatus.EXPIRED,
                                validTo)));
    }

    private static Coupon coupon(long userId, String requestId, int status, LocalDateTime validTo) {
        Coupon c = new Coupon();
        c.setId((long) requestId.hashCode());
        c.setCode("C" + requestId.hashCode());
        c.setUserId(userId);
        c.setRequestId(requestId);
        c.setStatus(status);
        c.setValidFrom(validTo.minusDays(3));
        c.setValidTo(validTo);
        return c;
    }
}
