package elm.coupon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.coupon.constant.CouponAction;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.model.CouponOption;
import elm.coupon.model.OrderSnapshot;
import elm.coupon.policy.CappedMerchantSharePolicy;
import elm.coupon.policy.CostSharePolicy;
import elm.coupon.rule.CategoryRule;
import elm.coupon.rule.CouponRuleRegistry;
import elm.coupon.rule.DiscountRule;
import elm.coupon.rule.FullReductionRule;
import elm.coupon.rule.NoThresholdRule;
import elm.coupon.service.impl.CouponUsageServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** 下单时的红包评估、推荐与核销。 规则用真实实现（纯函数），只 mock 数据访问。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("红包使用服务 CouponUsageService")
class CouponUsageServiceImplTest {

    private static final long CURRENT_USER = 1L;
    private static final long OTHER_USER = 999L;
    private static final long SHOP_A = 7L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 1, 10, 0);

    @Mock private CouponMapper couponMapper;

    @Mock private CouponTemplateMapper templateMapper;

    @Mock private CouponLogMapper logMapper;

    @Spy
    private CouponRuleRegistry ruleRegistry =
            new CouponRuleRegistry(
                    Arrays.asList(
                            new NoThresholdRule(),
                            new FullReductionRule(),
                            new DiscountRule(),
                            new CategoryRule(),
                            new elm.coupon.rule.FreeDeliveryRule()));

    /** CR-1：商家封顶 5 元 */
    @Spy
    private CostSharePolicy costSharePolicy =
            new CappedMerchantSharePolicy(new java.math.BigDecimal("5"));

    private CouponUsageServiceImpl usageService;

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
        usageService =
                new CouponUsageServiceImpl(
                        couponMapper,
                        templateMapper,
                        logMapper,
                        ruleRegistry,
                        costSharePolicy,
                        clock);
        UserContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));

        when(couponMapper.updateById(any())).thenReturn(1);
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    // ---------------- 评估与推荐 ----------------

    @Test
    @DisplayName("可用券按优惠额降序排在前，不可用券带原因排在后，不隐藏")
    void listOptions_ordersUsableFirstByDiscount() {
        CouponTemplate five = noThreshold(10L, 500);
        CouponTemplate twelve = fullReduction(11L, 1200, 3000);
        CouponTemplate eight = noThreshold(12L, 800);
        CouponTemplate farAway = fullReduction(13L, 2000, 9900); // 门槛 99，订单 50，不可用
        givenTemplates(five, twelve, eight, farAway);
        givenUserCoupons(
                coupon(1L, five), coupon(2L, twelve), coupon(3L, eight), coupon(4L, farAway));

        List<CouponOption> options = usageService.listOptions(order(5000));

        assertEquals(4, options.size(), "不可用的也要返回，置灰展示");
        assertEquals(1200, options.get(0).getDiscount());
        assertEquals(800, options.get(1).getDiscount());
        assertEquals(500, options.get(2).getDiscount());
        assertFalse(options.get(3).isUsable());
        assertTrue(options.get(3).getReason().contains("还差"));
    }

    @Test
    @DisplayName("推荐优惠额最大的可用券")
    void recommend_picksMaxDiscount() {
        CouponTemplate five = noThreshold(10L, 500);
        CouponTemplate twelve = fullReduction(11L, 1200, 3000);
        CouponTemplate eight = noThreshold(12L, 800);
        givenTemplates(five, twelve, eight);
        givenUserCoupons(coupon(1L, five), coupon(2L, twelve), coupon(3L, eight));

        Optional<CouponOption> best = usageService.recommend(order(5000));

        assertTrue(best.isPresent());
        assertEquals(1200, best.get().getDiscount());
    }

    @Test
    @DisplayName("没有可用券时不推荐")
    void recommend_emptyWhenNoneUsable() {
        CouponTemplate farAway = fullReduction(13L, 2000, 9900);
        givenTemplates(farAway);
        givenUserCoupons(coupon(4L, farAway));

        assertFalse(usageService.recommend(order(5000)).isPresent());
    }

    @Test
    @DisplayName("已过有效期的券不可用")
    void listOptions_marksExpired() {
        CouponTemplate t = noThreshold(10L, 500);
        givenTemplates(t);
        Coupon expired = coupon(1L, t);
        expired.setValidTo(NOW.minusMinutes(1));
        givenUserCoupons(expired);

        CouponOption option = usageService.listOptions(order(5000)).get(0);

        assertFalse(option.isUsable());
        assertTrue(option.getReason().contains("过期"));
    }

    @Test
    @DisplayName("未到生效时间的券不可用")
    void listOptions_marksNotYetValid() {
        CouponTemplate t = noThreshold(10L, 500);
        givenTemplates(t);
        Coupon future = coupon(1L, t);
        future.setValidFrom(NOW.plusDays(1));
        givenUserCoupons(future);

        assertFalse(usageService.listOptions(order(5000)).get(0).isUsable());
    }

    @Test
    @DisplayName("限定店铺的券在其他店铺不可用，原因说明不支持该店铺")
    void listOptions_marksWrongShop() {
        CouponTemplate t = noThreshold(10L, 500);
        t.setShopId(8L);
        givenTemplates(t);
        givenUserCoupons(coupon(1L, t));

        CouponOption option = usageService.listOptions(order(5000)).get(0);

        assertFalse(option.isUsable());
        assertTrue(option.getReason().contains("店铺"));
    }

    @Test
    @DisplayName("只评估未使用的券，已使用/已失效的不出现在列表")
    void listOptions_queriesOnlyUnused() {
        givenUserCoupons();

        usageService.listOptions(order(5000));

        assertTrue(capturedListSql().contains("status"), "查询条件要过滤状态");
        assertTrue(capturedListSql().contains("user_id"), "只查自己的券");
    }

    @Test
    @DisplayName("CR-2 免配送费券按配送费封顶，不按商品金额封顶")
    void evaluate_freeDeliveryCapsAtFee() {
        CouponTemplate t = noThreshold(20L, 0);
        t.setType(CouponType.FREE_DELIVERY);
        givenTemplates(t);
        when(couponMapper.selectOne(any())).thenReturn(coupon(5L, t));
        OrderSnapshot cheapOrderExpensiveFee = order(100); // 商品 1 元
        cheapOrderExpensiveFee.setDeliveryFee(300); // 配送费 3 元

        CouponOption option = usageService.evaluate("CODE5", cheapOrderExpensiveFee);

        assertEquals(300, option.getDiscount(), "作用于配送费的优惠不能被商品金额 1 元截断");
        assertEquals(elm.coupon.model.Evaluation.Target.DELIVERY, option.getTarget());
    }

    // ---------------- 核销 ----------------

    @Test
    @DisplayName("核销：置为已使用、记录订单、面额清零前写 USE 流水")
    void use_marksUsedAndWritesLog() {
        CouponTemplate t = fullReduction(11L, 1200, 3000);
        givenTemplates(t);
        Coupon c = coupon(2L, t);
        when(couponMapper.selectOne(any())).thenReturn(c);

        long discount = usageService.use(c.getCode(), order(5000), 60L);

        assertEquals(1200, discount);
        ArgumentCaptor<Coupon> captor = ArgumentCaptor.forClass(Coupon.class);
        verify(couponMapper).updateById(captor.capture());
        assertEquals(CouponStatus.USED, captor.getValue().getStatus());
        assertEquals(60L, captor.getValue().getOrderId());

        ArgumentCaptor<CouponLog> logCaptor = ArgumentCaptor.forClass(CouponLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals(CouponAction.USE, logCaptor.getValue().getAction());
        assertEquals(1200, logCaptor.getValue().getAmountBefore());
        // CR-1：12 元优惠，商家担封顶的 5 元，平台担剩下 7 元
        assertEquals(700, logCaptor.getValue().getPlatformShare());
        assertEquals(500, logCaptor.getValue().getMerchantShare());
        assertEquals("ORDER:60", logCaptor.getValue().getSource());
    }

    @Test
    @DisplayName("CR-1 核销时出资拆分交给策略，核销代码不自己算")
    void use_delegatesCostSplitToPolicy() {
        CouponTemplate t = noThreshold(10L, 300);
        givenTemplates(t);
        when(couponMapper.selectOne(any())).thenReturn(coupon(1L, t));

        usageService.use("c", order(5000), 60L);

        verify(costSharePolicy).split(300L);
        ArgumentCaptor<CouponLog> logCaptor = ArgumentCaptor.forClass(CouponLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals(300, logCaptor.getValue().getMerchantShare(), "3 元不到封顶，商家全担");
        assertEquals(0, logCaptor.getValue().getPlatformShare());
    }

    @Test
    @DisplayName("不可用的券不能核销，原因即异常消息")
    void use_rejectsUnusable() {
        CouponTemplate t = fullReduction(11L, 1200, 9900);
        givenTemplates(t);
        when(couponMapper.selectOne(any())).thenReturn(coupon(2L, t));

        BusinessException ex =
                assertThrows(
                        BusinessException.class, () -> usageService.use("any", order(5000), 60L));

        assertTrue(ex.getMessage().contains("还差"));
        verify(couponMapper, never()).updateById(any());
        verify(logMapper, never()).insert(any());
    }

    @Test
    @DisplayName("不能核销他人的券")
    void use_rejectsOtherUsersCoupon() {
        CouponTemplate t = noThreshold(10L, 500);
        givenTemplates(t);
        Coupon c = coupon(1L, t);
        c.setUserId(OTHER_USER);
        when(couponMapper.selectOne(any())).thenReturn(c);

        assertThrows(
                ForbiddenException.class, () -> usageService.use(c.getCode(), order(5000), 60L));
        verify(couponMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("券码不存在返回 404 语义")
    void use_rejectsMissingCode() {
        when(couponMapper.selectOne(any())).thenReturn(null);

        assertThrows(NotFoundException.class, () -> usageService.use("nope", order(5000), 60L));
    }

    @Test
    @DisplayName("已使用的券不能再核销")
    void use_rejectsAlreadyUsed() {
        CouponTemplate t = noThreshold(10L, 500);
        givenTemplates(t);
        Coupon used = coupon(1L, t);
        used.setStatus(CouponStatus.USED);
        when(couponMapper.selectOne(any())).thenReturn(used);

        assertThrows(
                BusinessException.class, () -> usageService.use(used.getCode(), order(5000), 60L));
        verify(couponMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("乐观锁更新失败即被并发抢先核销，本次拒绝且不写流水")
    void use_failsWhenOptimisticLockFails() {
        CouponTemplate t = noThreshold(10L, 500);
        givenTemplates(t);
        when(couponMapper.selectOne(any())).thenReturn(coupon(1L, t));
        when(couponMapper.updateById(any())).thenReturn(0);

        assertThrows(BusinessException.class, () -> usageService.use("c", order(5000), 60L));
        verify(logMapper, never()).insert(any());
    }

    // ---------------- CR-9 退券 ----------------

    @Test
    @DisplayName("CR-9 退券：被该订单核销的券退回未使用、清空订单号并写 RELEASE 流水")
    void release_restoresUnusedAndWritesLog() {
        CouponTemplate t = noThreshold(10L, 500);
        givenTemplates(t);
        Coupon used = coupon(1L, t);
        used.setStatus(CouponStatus.USED);
        used.setOrderId(60L);
        when(couponMapper.selectOne(any())).thenReturn(used);

        usageService.release(used.getCode(), 60L);

        ArgumentCaptor<Coupon> captor = ArgumentCaptor.forClass(Coupon.class);
        verify(couponMapper).updateById(captor.capture());
        assertEquals(CouponStatus.UNUSED, captor.getValue().getStatus());
        assertNull(captor.getValue().getOrderId());

        ArgumentCaptor<CouponLog> logCaptor = ArgumentCaptor.forClass(CouponLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals(CouponAction.RELEASE, logCaptor.getValue().getAction());
        assertEquals(0L, logCaptor.getValue().getAmountBefore());
        assertEquals(500L, logCaptor.getValue().getAmountAfter());
        assertEquals("ORDER:60", logCaptor.getValue().getSource());
    }

    @Test
    @DisplayName("CR-9 退券：券不是该订单核销的，拒绝")
    void release_rejectsMismatchedOrder() {
        CouponTemplate t = noThreshold(10L, 500);
        givenTemplates(t);
        Coupon used = coupon(1L, t);
        used.setStatus(CouponStatus.USED);
        used.setOrderId(61L);
        when(couponMapper.selectOne(any())).thenReturn(used);

        assertThrows(BusinessException.class, () -> usageService.release(used.getCode(), 60L));
        verify(couponMapper, never()).updateById(any());
        verify(logMapper, never()).insert(any());
    }

    @Test
    @DisplayName("CR-9 退券：券不存在抛 404 语义")
    void release_rejectsMissingCode() {
        when(couponMapper.selectOne(any())).thenReturn(null);

        assertThrows(NotFoundException.class, () -> usageService.release("nope", 60L));
    }

    // ---------------- 夹具 ----------------

    private CouponTemplate noThreshold(long id, long face) {
        CouponTemplate t = new CouponTemplate();
        t.setId(id);
        t.setName("无门槛 " + face);
        t.setType(CouponType.NO_THRESHOLD);
        t.setFaceValue(face);
        t.setThreshold(0L);
        return t;
    }

    private CouponTemplate fullReduction(long id, long face, long threshold) {
        CouponTemplate t = noThreshold(id, face);
        t.setType(CouponType.FULL_REDUCTION);
        t.setThreshold(threshold);
        return t;
    }

    private Coupon coupon(long id, CouponTemplate t) {
        Coupon c = new Coupon();
        c.setId(id);
        c.setCode("CODE" + id);
        c.setTemplateId(t.getId());
        c.setUserId(CURRENT_USER);
        c.setFaceValue(t.getFaceValue());
        c.setStatus(CouponStatus.UNUSED);
        c.setValidFrom(NOW.minusDays(1));
        c.setValidTo(NOW.plusDays(1));
        c.setInflateCount(0);
        c.setVersion(0);
        return c;
    }

    private void givenTemplates(CouponTemplate... templates) {
        for (CouponTemplate t : templates) {
            when(templateMapper.selectById(t.getId())).thenReturn(t);
        }
        when(templateMapper.selectBatchIds(any())).thenReturn(Arrays.asList(templates));
    }

    private void givenUserCoupons(Coupon... coupons) {
        when(couponMapper.selectList(any())).thenReturn(Arrays.asList(coupons));
    }

    private OrderSnapshot order(long itemsTotal) {
        return new OrderSnapshot(
                SHOP_A,
                itemsTotal,
                Collections.singletonList(new OrderSnapshot.Line(1L, itemsTotal)));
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
