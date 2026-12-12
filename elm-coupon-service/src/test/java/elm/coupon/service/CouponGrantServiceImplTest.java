package elm.coupon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.coupon.constant.CouponAction;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.constant.ValidMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.impl.CouponGrantServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 发放服务单元测试。
 *
 * <p>「绝不超发」的实现只有一处：先原子扣库存（UPDATE … WHERE remaining_stock > 0）， 扣不到就拒绝，扣到了才建券。本类用 InOrder 钉死这个顺序。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("红包发放服务 CouponGrantService")
class CouponGrantServiceImplTest {

    private static final long CURRENT_USER = 1L;
    private static final long TEMPLATE_ID = 10L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 1, 10, 0);

    @Mock private CouponTemplateMapper templateMapper;

    @Mock private CouponMapper couponMapper;

    @Mock private CouponLogMapper logMapper;

    private CouponGrantServiceImpl grantService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Coupon.class);
        TableInfoHelper.initTableInfo(assistant, CouponTemplate.class);
    }

    @BeforeEach
    void setUp() {
        Clock clock =
                Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        grantService =
                new CouponGrantServiceImpl(
                        templateMapper, couponMapper, logMapper, new SecureRandom(), clock, new elm.coupon.service.impl.ClaimableCouponCache(null, false));
        UserContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));

        when(templateMapper.lockForGrant(TEMPLATE_ID)).thenReturn(activeRelative());
        when(templateMapper.decrementStock(TEMPLATE_ID)).thenReturn(1);
        when(couponMapper.selectCount(any())).thenReturn(0);
        when(couponMapper.selectOne(any())).thenReturn(null);
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    // ---------------- 正常 ----------------

    @Test
    @DisplayName("领取成功生成一张待使用的券，面额取自模板，归属当前用户")
    void claim_createsCoupon() {
        grantService.claim(TEMPLATE_ID, "req-1");

        Coupon saved = savedCoupon();
        assertEquals(CURRENT_USER, saved.getUserId());
        assertEquals(TEMPLATE_ID, saved.getTemplateId());
        assertEquals(1200L, saved.getFaceValue());
        assertEquals(CouponStatus.UNUSED, saved.getStatus());
        assertEquals(0, saved.getInflateCount());
        assertEquals("req-1", saved.getRequestId());
    }

    @Test
    @DisplayName("券码随机生成且不可猜测，不暴露自增 id")
    void claim_generatesRandomCode() {
        grantService.claim(TEMPLATE_ID, "req-1");
        grantService.claim(TEMPLATE_ID, "req-2");

        ArgumentCaptor<Coupon> captor = ArgumentCaptor.forClass(Coupon.class);
        verify(couponMapper, times(2)).insert(captor.capture());
        String code1 = captor.getAllValues().get(0).getCode();
        String code2 = captor.getAllValues().get(1).getCode();
        assertNotNull(code1);
        assertTrue(code1.length() >= 16, "券码太短容易被枚举");
        assertNotEquals(code1, code2);
        assertTrue(code1.matches("[A-Za-z0-9]+"), "券码只含字母数字，便于展示与输入");
    }

    @Test
    @DisplayName("相对有效期：领取时刻起算 N 小时")
    void claim_setsRelativeValidity() {
        grantService.claim(TEMPLATE_ID, "req-1");

        Coupon saved = savedCoupon();
        assertEquals(NOW, saved.getValidFrom());
        assertEquals(NOW.plusHours(72), saved.getValidTo(), "3/1 10:00 领取，72h 后即 3/4 10:00");
    }

    @Test
    @DisplayName("固定有效期：直接沿用模板的起止")
    void claim_setsFixedValidity() {
        CouponTemplate fixed = activeRelative();
        fixed.setValidMode(ValidMode.FIXED);
        fixed.setValidFrom(LocalDateTime.of(2026, 3, 1, 0, 0));
        fixed.setValidTo(LocalDateTime.of(2026, 3, 7, 23, 59, 59));
        when(templateMapper.lockForGrant(TEMPLATE_ID)).thenReturn(fixed);

        grantService.claim(TEMPLATE_ID, "req-1");

        Coupon saved = savedCoupon();
        assertEquals(fixed.getValidFrom(), saved.getValidFrom());
        assertEquals(fixed.getValidTo(), saved.getValidTo());
    }

    @Test
    @DisplayName("先原子扣库存，再建券——顺序不可颠倒")
    void claim_decrementsStockBeforeInsert() {
        grantService.claim(TEMPLATE_ID, "req-1");

        InOrder order = inOrder(templateMapper, couponMapper);
        order.verify(templateMapper).decrementStock(TEMPLATE_ID);
        order.verify(couponMapper).insert(any(Coupon.class));
    }

    @Test
    @DisplayName("每次发放写一条 GRANT 流水")
    void claim_writesGrantLog() {
        grantService.claim(TEMPLATE_ID, "req-1");

        ArgumentCaptor<CouponLog> captor = ArgumentCaptor.forClass(CouponLog.class);
        verify(logMapper, times(1)).insert(captor.capture());
        CouponLog log = captor.getValue();
        assertEquals(CouponAction.GRANT, log.getAction());
        assertEquals(CURRENT_USER, log.getUserId());
        assertEquals(0L, log.getAmountBefore());
        assertEquals(1200L, log.getAmountAfter());
        assertEquals("CLAIM", log.getSource());
    }

    @Test
    @DisplayName("系统发放指定用户，来源记入流水")
    void grantTo_usesGivenUserAndSource() {
        grantService.grantTo(99L, TEMPLATE_ID, "req-1", "REGISTER");

        assertEquals(99L, savedCoupon().getUserId());
        ArgumentCaptor<CouponLog> captor = ArgumentCaptor.forClass(CouponLog.class);
        verify(logMapper).insert(captor.capture());
        assertEquals(99L, captor.getValue().getUserId());
        assertEquals("REGISTER", captor.getValue().getSource());
    }

    // ---------------- 幂等 ----------------

    @Test
    @DisplayName("同一 requestId 重放返回已有的券，不扣库存不再建券")
    void claim_returnsExistingForSameRequestId() {
        Coupon existing = new Coupon();
        existing.setId(500L);
        existing.setUserId(CURRENT_USER);
        existing.setTemplateId(TEMPLATE_ID);
        existing.setRequestId("req-1");
        when(couponMapper.selectOne(any())).thenReturn(existing);

        Coupon result = grantService.claim(TEMPLATE_ID, "req-1");

        assertSame(existing, result);
        verify(templateMapper, never()).decrementStock(anyLong());
        verify(couponMapper, never()).insert(any());
        verify(logMapper, never()).insert(any());
    }

    // ---------------- 业务规则 ----------------

    @Test
    @DisplayName("库存扣减失败即已抢完，不建券不写流水")
    void claim_rejectsWhenSoldOut() {
        when(templateMapper.decrementStock(TEMPLATE_ID)).thenReturn(0);

        assertThrows(BusinessException.class, () -> grantService.claim(TEMPLATE_ID, "req-1"));
        verify(couponMapper, never()).insert(any());
        verify(logMapper, never()).insert(any());
    }

    @Test
    @DisplayName("达到每人限领张数时拒绝，且不动库存")
    void claim_rejectsOverPerUserLimit() {
        when(couponMapper.selectCount(any())).thenReturn(1); // 限领 1，已领 1

        assertThrows(BusinessException.class, () -> grantService.claim(TEMPLATE_ID, "req-1"));
        verify(templateMapper, never()).decrementStock(anyLong());
    }

    @Test
    @DisplayName("模板未生效（草稿/已暂停/已结束）时拒绝，且不动库存")
    void claim_rejectsInactiveTemplate() {
        for (int status :
                new int[] {TemplateStatus.DRAFT, TemplateStatus.PAUSED, TemplateStatus.ENDED}) {
            CouponTemplate t = activeRelative();
            t.setStatus(status);
            when(templateMapper.lockForGrant(TEMPLATE_ID)).thenReturn(t);

            assertThrows(
                    BusinessException.class,
                    () -> grantService.claim(TEMPLATE_ID, "req-" + status),
                    "状态 " + status + " 不该允许领取");
        }
        verify(templateMapper, never()).decrementStock(anyLong());
    }

    @Test
    @DisplayName("固定有效期已过时拒绝领取")
    void claim_rejectsOutsideFixedWindow() {
        CouponTemplate fixed = activeRelative();
        fixed.setValidMode(ValidMode.FIXED);
        fixed.setValidFrom(LocalDateTime.of(2026, 2, 1, 0, 0));
        fixed.setValidTo(LocalDateTime.of(2026, 2, 28, 23, 59)); // 早于 NOW
        when(templateMapper.lockForGrant(TEMPLATE_ID)).thenReturn(fixed);

        assertThrows(BusinessException.class, () -> grantService.claim(TEMPLATE_ID, "req-1"));
        verify(templateMapper, never()).decrementStock(anyLong());
    }

    @Test
    @DisplayName("模板不存在返回 404 语义")
    void claim_rejectsMissingTemplate() {
        when(templateMapper.lockForGrant(TEMPLATE_ID)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> grantService.claim(TEMPLATE_ID, "req-1"));
    }

    // ---------------- 夹具 ----------------

    /** 生效中、满 30 减 12、领取后 72h、每人 1 张 */
    private CouponTemplate activeRelative() {
        CouponTemplate t = new CouponTemplate();
        t.setId(TEMPLATE_ID);
        t.setName("满 30 减 12");
        t.setType(CouponType.FULL_REDUCTION);
        t.setFaceValue(1200L);
        t.setThreshold(3000L);
        t.setValidMode(ValidMode.RELATIVE);
        t.setValidHours(72);
        t.setTotalStock(100);
        t.setRemainingStock(50);
        t.setPerUserLimit(1);
        t.setStatus(TemplateStatus.ACTIVE);
        t.setInflatable(false);
        return t;
    }

    private Coupon savedCoupon() {
        ArgumentCaptor<Coupon> captor = ArgumentCaptor.forClass(Coupon.class);
        verify(couponMapper).insert(captor.capture());
        return captor.getValue();
    }
}
