package elm.coupon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.ParamException;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.impl.CouponQueryServiceImpl;
import elm.coupon.vo.CouponVO;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 我的红包三个 Tab。过期是惰性判定：库里状态还是"待使用"但已过 validTo 的，归到"已失效"。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("我的红包查询 CouponQueryService")
class CouponQueryServiceImplTest {

    private static final long CURRENT_USER = 1L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 1, 10, 0);

    @Mock private CouponMapper couponMapper;

    @Mock private CouponTemplateMapper templateMapper;

    private CouponQueryServiceImpl queryService;

    private final CouponTemplate template = template();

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
        queryService = new CouponQueryServiceImpl(couponMapper, templateMapper, clock);
        UserContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));

        when(templateMapper.selectBatchIds(any())).thenReturn(Collections.singletonList(template));
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    @Test
    @DisplayName("待使用 Tab：只含未过期的待使用券，按到期时间升序（先过期的排前面）")
    void listMine_unusedSortedByExpiry() {
        given(
                coupon("LATER", CouponStatus.UNUSED, NOW.plusDays(5)),
                coupon("SOON", CouponStatus.UNUSED, NOW.plusHours(2)),
                coupon("GONE", CouponStatus.UNUSED, NOW.minusHours(1)), // 库里还是待使用，但已过期
                coupon("USED", CouponStatus.USED, NOW.plusDays(5)));

        List<CouponVO> list = queryService.listMine("unused");

        assertEquals(2, list.size());
        assertEquals("SOON", list.get(0).getCode(), "即将过期的排最前");
        assertEquals("LATER", list.get(1).getCode());
    }

    @Test
    @DisplayName("已失效 Tab：库里标过期的 + 待使用但已过 validTo 的都算")
    void listMine_expiredIncludesLazilyExpired() {
        given(
                coupon("MARKED", CouponStatus.EXPIRED, NOW.minusDays(3)),
                coupon("LAZY", CouponStatus.UNUSED, NOW.minusHours(1)),
                coupon("ALIVE", CouponStatus.UNUSED, NOW.plusDays(1)));

        List<CouponVO> list = queryService.listMine("expired");

        assertEquals(2, list.size());
        assertTrue(
                list.stream().allMatch(vo -> vo.getStatus() == CouponStatus.EXPIRED),
                "展示状态统一为已失效，不管库里是不是还写着待使用");
    }

    @Test
    @DisplayName("已使用 Tab 只含已使用的券")
    void listMine_usedOnlyUsed() {
        given(
                coupon("USED", CouponStatus.USED, NOW.plusDays(5)),
                coupon("ALIVE", CouponStatus.UNUSED, NOW.plusDays(1)));

        List<CouponVO> list = queryService.listMine("used");

        assertEquals(1, list.size());
        assertEquals("USED", list.get(0).getCode());
    }

    @Test
    @DisplayName("tab 为空时按待使用处理")
    void listMine_defaultsToUnused() {
        given(coupon("ALIVE", CouponStatus.UNUSED, NOW.plusDays(1)));

        assertEquals(1, queryService.listMine(null).size());
        assertEquals(1, queryService.listMine("").size());
    }

    @Test
    @DisplayName("不认识的 tab 拒绝")
    void listMine_rejectsUnknownTab() {
        assertThrows(ParamException.class, () -> queryService.listMine("all"));
    }

    @Test
    @DisplayName("只查当前用户的券")
    void listMine_scopesToCurrentUser() {
        given();

        queryService.listMine("unused");

        assertTrue(capturedListSql().contains("user_id"));
    }

    @Test
    @DisplayName("VO 用元展示金额，带模板名，不暴露内部字段")
    void listMine_mapsToVo() {
        given(coupon("ALIVE", CouponStatus.UNUSED, NOW.plusDays(1)));

        CouponVO vo = queryService.listMine("unused").get(0);

        assertEquals("满 30 减 12", vo.getTemplateName());
        assertEquals(0, new BigDecimal("12.00").compareTo(vo.getFaceValue()));
        assertEquals(0, new BigDecimal("30.00").compareTo(vo.getThreshold()));
        assertEquals(CouponStatus.UNUSED, vo.getStatus());
    }

    // ---------------- 夹具 ----------------

    private static CouponTemplate template() {
        CouponTemplate t = new CouponTemplate();
        t.setId(11L);
        t.setName("满 30 减 12");
        t.setType(CouponType.FULL_REDUCTION);
        t.setFaceValue(1200L);
        t.setThreshold(3000L);
        t.setInflatable(false);
        return t;
    }

    private Coupon coupon(String code, int status, LocalDateTime validTo) {
        Coupon c = new Coupon();
        c.setId((long) code.hashCode());
        c.setCode(code);
        c.setTemplateId(11L);
        c.setUserId(CURRENT_USER);
        c.setFaceValue(1200L);
        c.setStatus(status);
        c.setValidFrom(NOW.minusDays(10));
        c.setValidTo(validTo);
        c.setInflateCount(0);
        return c;
    }

    private void given(Coupon... coupons) {
        when(couponMapper.selectList(any())).thenReturn(Arrays.asList(coupons));
    }

    @SuppressWarnings("unchecked")
    private String capturedListSql() {
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Coupon>>
                captor =
                        ArgumentCaptor.forClass(
                                com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
                                        .class);
        verify(couponMapper).selectList(captor.capture());
        return captor.getValue().getTargetSql();
    }
}
