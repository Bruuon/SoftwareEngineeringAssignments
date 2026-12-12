package elm.coupon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.coupon.constant.CouponType;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.constant.ValidMode;
import elm.coupon.dto.CreateTemplateDTO;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.impl.CouponTemplateServiceImpl;
import elm.coupon.vo.ClaimableCouponTemplateVO;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/** 模板管理单元测试。 运营在后台自助配置，所以入参校验必须严：一条错误配置上线就是资损。 金额在边界处由元转为分，模块内不再出现小数。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("红包模板服务 CouponTemplateService")
class CouponTemplateServiceImplTest {

    @Mock private CouponTemplateMapper templateMapper;

    @Mock private CouponMapper couponMapper;

    @org.mockito.Spy
    private elm.coupon.service.impl.ClaimableCouponCache cache =
            new elm.coupon.service.impl.ClaimableCouponCache(null, false);

    @InjectMocks private CouponTemplateServiceImpl templateService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, CouponTemplate.class);
        TableInfoHelper.initTableInfo(assistant, Coupon.class);
    }

    @AfterEach
    void cleanup() {
        UserContext.remove();
    }

    // ---------------- 列表 ----------------

    @Test
    @DisplayName("运营列表：不传状态则查全部，按 id 倒序")
    void list_returnsAllNewestFirst() {
        templateService.list(null, null);

        ArgumentCaptor<LambdaQueryWrapper<CouponTemplate>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(templateMapper).selectList(captor.capture());
        String sql = captor.getValue().getTargetSql().toLowerCase();
        assertFalse(sql.contains("status"));
        assertTrue(sql.contains("order by id desc"));
    }

    @Test
    @DisplayName("运营列表：传状态则按状态过滤")
    void list_filtersByStatus() {
        templateService.list(TemplateStatus.ACTIVE, null);

        ArgumentCaptor<LambdaQueryWrapper<CouponTemplate>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(templateMapper).selectList(captor.capture());
        assertTrue(captor.getValue().getTargetSql().toLowerCase().contains("status = ?"));
    }

    @Test
    @DisplayName("商家列表：只看自己店铺的专属券")
    void list_filtersByShop() {
        templateService.list(null, 900004L);

        ArgumentCaptor<LambdaQueryWrapper<CouponTemplate>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(templateMapper).selectList(captor.capture());
        String sql = captor.getValue().getTargetSql().toLowerCase();
        assertTrue(sql.contains("shop_id = ?"));
        assertFalse(sql.contains("status"));
    }

    @Test
    @DisplayName("领券中心：列出生效中的模板，库存状态由 VO 表达")
    void listClaimable_onlyActiveTemplates() {
        templateService.listClaimable(null);

        ArgumentCaptor<LambdaQueryWrapper<CouponTemplate>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(templateMapper).selectList(captor.capture());
        String sql = captor.getValue().getTargetSql().toLowerCase();
        assertTrue(sql.contains("status = ?"));
        assertFalse(sql.contains("remaining_stock > ?"));
        assertFalse(sql.contains("shop_id"));
    }

    @Test
    @DisplayName("店铺详情页领券：平台通用券（shop_id 为空）加该店专属券")
    void listClaimable_platformPlusShop() {
        templateService.listClaimable(900004L);

        ArgumentCaptor<LambdaQueryWrapper<CouponTemplate>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(templateMapper).selectList(captor.capture());
        String sql = captor.getValue().getTargetSql().toLowerCase();
        assertTrue(sql.contains("shop_id is null or shop_id = ?"));
    }

    @Test
    @DisplayName("领券中心：按当前用户已领取数量返回可领状态")
    void listClaimable_marksClaimableWhenUnderLimit() {
        UserContext.setCurrentUser(new LoginUser(7L, UserRole.CUSTOMER));
        CouponTemplate template = activeTemplate(11L, 2);
        when(templateMapper.selectList(any())).thenReturn(Collections.singletonList(template));
        when(couponMapper.selectCount(any())).thenReturn(1);

        List<ClaimableCouponTemplateVO> list = templateService.listClaimable(null);

        assertEquals(1, list.get(0).getClaimedCount());
        assertEquals(2, list.get(0).getClaimLimit());
        assertTrue(list.get(0).getClaimable());
        assertEquals(null, list.get(0).getUnavailableReason());
    }

    @Test
    @DisplayName("领券中心：当前用户达到限领时返回已达上限")
    void listClaimable_marksUnclaimableWhenAtLimit() {
        UserContext.setCurrentUser(new LoginUser(7L, UserRole.CUSTOMER));
        CouponTemplate template = activeTemplate(11L, 2);
        when(templateMapper.selectList(any())).thenReturn(Collections.singletonList(template));
        when(couponMapper.selectCount(any())).thenReturn(2);

        ClaimableCouponTemplateVO vo = templateService.listClaimable(null).get(0);

        assertEquals(2, vo.getClaimedCount());
        assertEquals(2, vo.getClaimLimit());
        assertFalse(vo.getClaimable());
        assertEquals("已达领取上限", vo.getUnavailableReason());
    }

    @Test
    @DisplayName("领券中心：超过限领也保持不可领取")
    void listClaimable_marksUnclaimableWhenOverLimit() {
        UserContext.setCurrentUser(new LoginUser(7L, UserRole.CUSTOMER));
        CouponTemplate template = activeTemplate(11L, 1);
        when(templateMapper.selectList(any())).thenReturn(Collections.singletonList(template));
        when(couponMapper.selectCount(any())).thenReturn(2);

        ClaimableCouponTemplateVO vo = templateService.listClaimable(null).get(0);

        assertFalse(vo.getClaimable());
        assertEquals("已达领取上限", vo.getUnavailableReason());
    }

    @Test
    @DisplayName("领券中心：未达限领但无库存时返回已抢光")
    void listClaimable_marksSoldOutWhenNoStock() {
        UserContext.setCurrentUser(new LoginUser(7L, UserRole.CUSTOMER));
        CouponTemplate template = activeTemplate(11L, 2);
        template.setRemainingStock(0);
        when(templateMapper.selectList(any())).thenReturn(Collections.singletonList(template));
        when(couponMapper.selectCount(any())).thenReturn(1);

        ClaimableCouponTemplateVO vo = templateService.listClaimable(null).get(0);

        assertFalse(vo.getClaimable());
        assertEquals("已抢光", vo.getUnavailableReason());
    }

    // ---------------- 创建：正常 ----------------

    @Test
    @DisplayName("新建模板落库为草稿，剩余库存等于总量")
    void create_savesAsDraft() {
        templateService.create(fullReduction());

        CouponTemplate saved = captured();
        assertEquals(TemplateStatus.DRAFT, saved.getStatus());
        assertEquals(100, saved.getRemainingStock());
        assertEquals(100, saved.getTotalStock());
    }

    @Test
    @DisplayName("对外金额为元，入库一律转为分")
    void create_convertsYuanToCents() {
        templateService.create(fullReduction());

        CouponTemplate saved = captured();
        assertEquals(1200L, saved.getFaceValue(), "12.00 元 = 1200 分");
        assertEquals(3000L, saved.getThreshold(), "30.00 元 = 3000 分");
    }

    @Test
    @DisplayName("折扣券记录折扣率与封顶金额")
    void create_savesDiscountFields() {
        templateService.create(discount());

        CouponTemplate saved = captured();
        assertEquals(80, saved.getDiscountRate());
        assertEquals(1000L, saved.getMaxDiscount());
    }

    // ---------------- 创建：参数校验 ----------------

    @Test
    @DisplayName("名称为空时拒绝")
    void create_rejectsBlankName() {
        CreateTemplateDTO dto = fullReduction();
        dto.setName("  ");

        assertThrows(ParamException.class, () -> templateService.create(dto));
        verify(templateMapper, never()).insert(any());
    }

    @Test
    @DisplayName("未知类型时拒绝")
    void create_rejectsUnknownType() {
        CreateTemplateDTO dto = fullReduction();
        dto.setType(9);

        assertThrows(ParamException.class, () -> templateService.create(dto));
    }

    @Test
    @DisplayName("非折扣券面额必须大于 0")
    void create_rejectsNonPositiveFaceValue() {
        CreateTemplateDTO dto = fullReduction();
        dto.setFaceValue(BigDecimal.ZERO);

        assertThrows(ParamException.class, () -> templateService.create(dto));
    }

    @Test
    @DisplayName("金额精度超过分时拒绝，不做四舍五入")
    void create_rejectsSubCentAmount() {
        CreateTemplateDTO dto = fullReduction();
        dto.setFaceValue(new BigDecimal("12.005"));

        assertThrows(
                ParamException.class, () -> templateService.create(dto), "0.005 元这种需要舍入的金额从入口就该拦下");
    }

    @Test
    @DisplayName("门槛不能为负")
    void create_rejectsNegativeThreshold() {
        CreateTemplateDTO dto = fullReduction();
        dto.setThreshold(new BigDecimal("-1"));

        assertThrows(ParamException.class, () -> templateService.create(dto));
    }

    @Test
    @DisplayName("折扣券必须有封顶金额且折扣率在 1~99 之间")
    void create_rejectsDiscountWithoutCap() {
        CreateTemplateDTO noCap = discount();
        noCap.setMaxDiscount(null);
        assertThrows(ParamException.class, () -> templateService.create(noCap));

        CreateTemplateDTO badRate = discount();
        badRate.setDiscountRate(100);
        assertThrows(ParamException.class, () -> templateService.create(badRate));
    }

    @Test
    @DisplayName("品类券必须指定分类")
    void create_rejectsCategoryTypeWithoutCategory() {
        CreateTemplateDTO dto = fullReduction();
        dto.setType(CouponType.CATEGORY);
        dto.setCategoryId(null);

        assertThrows(ParamException.class, () -> templateService.create(dto));
    }

    @Test
    @DisplayName("固定有效期模式必须有起止且起早于止")
    void create_rejectsBadFixedWindow() {
        CreateTemplateDTO missing = fullReduction();
        missing.setValidMode(ValidMode.FIXED);
        missing.setValidFrom(null);
        assertThrows(ParamException.class, () -> templateService.create(missing));

        CreateTemplateDTO reversed = fullReduction();
        reversed.setValidMode(ValidMode.FIXED);
        reversed.setValidFrom(LocalDateTime.of(2026, 9, 20, 0, 0));
        reversed.setValidTo(LocalDateTime.of(2026, 9, 19, 0, 0));
        assertThrows(ParamException.class, () -> templateService.create(reversed));
    }

    @Test
    @DisplayName("相对有效期模式必须指定小时数且大于 0")
    void create_rejectsRelativeModeWithoutHours() {
        CreateTemplateDTO dto = fullReduction();
        dto.setValidHours(0);

        assertThrows(ParamException.class, () -> templateService.create(dto));
    }

    @Test
    @DisplayName("发放总量与每人限领都必须大于 0")
    void create_rejectsNonPositiveStockOrLimit() {
        CreateTemplateDTO noStock = fullReduction();
        noStock.setTotalStock(0);
        assertThrows(ParamException.class, () -> templateService.create(noStock));

        CreateTemplateDTO noLimit = fullReduction();
        noLimit.setPerUserLimit(0);
        assertThrows(ParamException.class, () -> templateService.create(noLimit));
    }

    @Test
    @DisplayName("可膨胀模板必须配齐上限、区间、次数与膨胀后有效期")
    void create_rejectsInflatableWithoutBounds() {
        CreateTemplateDTO dto = inflatable();
        dto.setInflateMax(new BigDecimal("4.00")); // 上限低于基础面额
        assertThrows(ParamException.class, () -> templateService.create(dto));

        CreateTemplateDTO badStep = inflatable();
        badStep.setInflateMinStep(new BigDecimal("9.00")); // 下限大于上限
        assertThrows(ParamException.class, () -> templateService.create(badStep));

        CreateTemplateDTO noTimes = inflatable();
        noTimes.setInflateTimes(0);
        assertThrows(ParamException.class, () -> templateService.create(noTimes));
    }

    @Test
    @DisplayName("CR-2 免配送费券允许面额为 0（表示全免）")
    void create_allowsZeroFaceValueForFreeDelivery() {
        CreateTemplateDTO dto = fullReduction();
        dto.setName("满 20 免运费");
        dto.setType(CouponType.FREE_DELIVERY);
        dto.setFaceValue(BigDecimal.ZERO);
        dto.setThreshold(new BigDecimal("20.00"));

        templateService.create(dto);

        CouponTemplate saved = captured();
        assertEquals(0L, saved.getFaceValue());
        assertEquals(CouponType.FREE_DELIVERY, saved.getType());
    }

    @Test
    @DisplayName("CR-4 可膨胀模板缺省随机模式")
    void create_defaultsInflateModeToRandom() {
        templateService.create(inflatable());

        assertEquals(elm.coupon.constant.InflateMode.RANDOM, captured().getInflateMode());
    }

    @Test
    @DisplayName("CR-4 任务模式：任务增幅按元传入、按分存为 JSON")
    void create_storesTaskRulesAsCents() {
        CreateTemplateDTO dto = inflatable();
        dto.setInflateMode(elm.coupon.constant.InflateMode.TASK);
        java.util.Map<String, BigDecimal> rules = new java.util.LinkedHashMap<>();
        rules.put("BROWSE_SHOPS", new BigDecimal("2.00"));
        rules.put("SHARE", new BigDecimal("3.00"));
        dto.setInflateTaskRules(rules);
        dto.setInflateMinStep(null);
        dto.setInflateMaxStep(null);

        templateService.create(dto);

        CouponTemplate saved = captured();
        assertEquals(elm.coupon.constant.InflateMode.TASK, saved.getInflateMode());
        assertEquals(
                200L,
                elm.coupon.support.TaskRules.parse(saved.getInflateTaskRules())
                        .get("BROWSE_SHOPS"));
        assertEquals(
                300L, elm.coupon.support.TaskRules.parse(saved.getInflateTaskRules()).get("SHARE"));
    }

    @Test
    @DisplayName("CR-4 任务模式必须配至少一个任务且增幅为正；随机模式仍要区间")
    void create_validatesByInflateMode() {
        CreateTemplateDTO noRules = inflatable();
        noRules.setInflateMode(elm.coupon.constant.InflateMode.TASK);
        noRules.setInflateTaskRules(java.util.Collections.emptyMap());
        assertThrows(ParamException.class, () -> templateService.create(noRules));

        CreateTemplateDTO zeroRule = inflatable();
        zeroRule.setInflateMode(elm.coupon.constant.InflateMode.TASK);
        zeroRule.setInflateTaskRules(java.util.Collections.singletonMap("SHARE", BigDecimal.ZERO));
        assertThrows(ParamException.class, () -> templateService.create(zeroRule));

        CreateTemplateDTO randomNoRange = inflatable();
        randomNoRange.setInflateMinStep(null);
        assertThrows(ParamException.class, () -> templateService.create(randomNoRange));
    }

    // ---------------- 状态机 ----------------

    @Test
    @DisplayName("草稿可上线为生效中")
    void activate_fromDraft() {
        when(templateMapper.selectById(1L)).thenReturn(template(TemplateStatus.DRAFT));

        templateService.activate(1L);

        assertEquals(TemplateStatus.ACTIVE, updated().getStatus());
    }

    @Test
    @DisplayName("已暂停可恢复为生效中")
    void activate_fromPaused() {
        when(templateMapper.selectById(1L)).thenReturn(template(TemplateStatus.PAUSED));

        templateService.activate(1L);

        assertEquals(TemplateStatus.ACTIVE, updated().getStatus());
    }

    @Test
    @DisplayName("已结束不可再上线")
    void activate_rejectsEnded() {
        when(templateMapper.selectById(1L)).thenReturn(template(TemplateStatus.ENDED));

        assertThrows(BusinessException.class, () -> templateService.activate(1L));
        verify(templateMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("生效中可一键暂停")
    void pause_fromActive() {
        when(templateMapper.selectById(1L)).thenReturn(template(TemplateStatus.ACTIVE));

        templateService.pause(1L);

        assertEquals(TemplateStatus.PAUSED, updated().getStatus());
    }

    @Test
    @DisplayName("草稿没有上线，谈不上暂停")
    void pause_rejectsDraft() {
        when(templateMapper.selectById(1L)).thenReturn(template(TemplateStatus.DRAFT));

        assertThrows(BusinessException.class, () -> templateService.pause(1L));
    }

    @Test
    @DisplayName("任意状态可结束，结束不可逆")
    void end_fromAnyState() {
        when(templateMapper.selectById(1L)).thenReturn(template(TemplateStatus.ACTIVE));

        templateService.end(1L);

        assertEquals(TemplateStatus.ENDED, updated().getStatus());
    }

    @Test
    @DisplayName("模板不存在返回 404 语义")
    void getById_rejectsMissing() {
        when(templateMapper.selectById(1L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> templateService.getById(1L));
    }

    // ---------------- 夹具 ----------------

    /** 满 30 减 12，领取后 72 小时有效，限量 100，每人 1 张 */
    private CreateTemplateDTO fullReduction() {
        CreateTemplateDTO dto = new CreateTemplateDTO();
        dto.setName("满 30 减 12");
        dto.setType(CouponType.FULL_REDUCTION);
        dto.setFaceValue(new BigDecimal("12.00"));
        dto.setThreshold(new BigDecimal("30.00"));
        dto.setValidMode(ValidMode.RELATIVE);
        dto.setValidHours(72);
        dto.setTotalStock(100);
        dto.setPerUserLimit(1);
        dto.setInflatable(false);
        return dto;
    }

    /** 满 20 打 8 折，最高减 10 */
    private CreateTemplateDTO discount() {
        CreateTemplateDTO dto = fullReduction();
        dto.setName("满 20 打 8 折");
        dto.setType(CouponType.DISCOUNT);
        dto.setFaceValue(null);
        dto.setThreshold(new BigDecimal("20.00"));
        dto.setDiscountRate(80);
        dto.setMaxDiscount(new BigDecimal("10.00"));
        return dto;
    }

    /** 5 元可膨胀至 20，每次 [0.5, 8]，可膨 2 次，膨后 24h */
    private CreateTemplateDTO inflatable() {
        CreateTemplateDTO dto = fullReduction();
        dto.setName("5 元膨胀神券");
        dto.setType(CouponType.NO_THRESHOLD);
        dto.setFaceValue(new BigDecimal("5.00"));
        dto.setThreshold(BigDecimal.ZERO);
        dto.setInflatable(true);
        dto.setInflateMax(new BigDecimal("20.00"));
        dto.setInflateMinStep(new BigDecimal("0.50"));
        dto.setInflateMaxStep(new BigDecimal("8.00"));
        dto.setInflateTimes(2);
        dto.setInflateValidHours(24);
        return dto;
    }

    private CouponTemplate template(int status) {
        CouponTemplate t = new CouponTemplate();
        t.setId(1L);
        t.setStatus(status);
        return t;
    }

    private CouponTemplate activeTemplate(Long id, int perUserLimit) {
        CouponTemplate t = new CouponTemplate();
        t.setId(id);
        t.setName("新人无门槛 5 元");
        t.setType(CouponType.NO_THRESHOLD);
        t.setFaceValue(500L);
        t.setThreshold(0L);
        t.setStatus(TemplateStatus.ACTIVE);
        t.setRemainingStock(10);
        t.setTotalStock(10);
        t.setPerUserLimit(perUserLimit);
        t.setInflatable(false);
        return t;
    }

    /** 新建走 insert */
    private CouponTemplate captured() {
        ArgumentCaptor<CouponTemplate> captor = ArgumentCaptor.forClass(CouponTemplate.class);
        verify(templateMapper).insert(captor.capture());
        return captor.getValue();
    }

    /** 状态流转走 updateById */
    private CouponTemplate updated() {
        ArgumentCaptor<CouponTemplate> captor = ArgumentCaptor.forClass(CouponTemplate.class);
        verify(templateMapper).updateById(captor.capture());
        return captor.getValue();
    }
}
