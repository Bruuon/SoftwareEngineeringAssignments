package elm.coupon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import elm.coupon.constant.InflateMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.inflate.InflateStrategyRegistry;
import elm.coupon.inflate.RandomInflateStrategy;
import elm.coupon.inflate.TaskInflateStrategy;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.impl.CouponInflateServiceImpl;
import elm.coupon.vo.InflateResultVO;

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
import java.util.concurrent.atomic.AtomicLong;

/** 膨胀。验收 §8.2 的 B1–B6 全在这里（B4 并发另见集成测试）。 随机数注入固定值，结果可钉死；时钟固定，有效期可钉死。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("红包膨胀 CouponInflateService")
class CouponInflateServiceImplTest {

    private static final long CURRENT_USER = 1L;
    private static final long OTHER_USER = 999L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 1, 10, 0);

    @Mock private CouponMapper couponMapper;

    @Mock private CouponTemplateMapper templateMapper;

    @Mock private CouponLogMapper logMapper;

    private CouponInflateServiceImpl inflateService;

    /** 随机策略的随机源由各用例按需替换 */
    private final RandomInflateStrategy randomStrategy = new RandomInflateStrategy();

    private CouponTemplate template;
    private Coupon coupon;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Coupon.class);
        TableInfoHelper.initTableInfo(assistant, CouponLog.class);
    }

    @BeforeEach
    void setUp() {
        UserContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));
        randomStrategy.setRandom((min, max) -> 300); // 默认每次 +3 元
        InflateStrategyRegistry strategies =
                new InflateStrategyRegistry(
                        Arrays.asList(randomStrategy, new TaskInflateStrategy(logMapper)));

        Clock clock =
                Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        inflateService =
                new CouponInflateServiceImpl(
                        couponMapper, templateMapper, logMapper, clock, strategies);
        when(logMapper.selectCount(any())).thenReturn(0);
        // 5 元起、上限 20、每次 [0.5, 8]、可膨 2 次、膨后 24h
        template = inflatable(500, 2000, 50, 800, 2, 24);
        coupon = coupon(template, 500, 0, NOW.plusDays(7));
        when(templateMapper.selectById(template.getId())).thenReturn(template);
        when(couponMapper.selectOne(any())).thenReturn(coupon);
        when(couponMapper.updateById(any())).thenReturn(1);
        when(logMapper.selectOne(any())).thenReturn(null);
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    // ---------------- B1 / B2 / B6：面额 ----------------

    @Test
    @DisplayName("B1 在随机区间内取增幅加到面额上")
    void inflate_addsRandomDelta() {
        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1");

        assertEquals(800L, updatedCoupon().getFaceValue(), "5.00 + 3.00 = 8.00");
        assertEquals(0, new BigDecimal("5.00").compareTo(result.getBefore()));
        assertEquals(0, new BigDecimal("8.00").compareTo(result.getAfter()));
        assertEquals(0, new BigDecimal("3.00").compareTo(result.getDelta()));
    }

    @Test
    @DisplayName("随机增幅的区间就是模板配置的 [下限, 上限]")
    void inflate_drawsWithinConfiguredRange() {
        AtomicLong seenMin = new AtomicLong();
        AtomicLong seenMax = new AtomicLong();
        randomStrategy.setRandom(
                (min, max) -> {
                    seenMin.set(min);
                    seenMax.set(max);
                    return min;
                });

        inflateService.inflate(coupon.getCode(), "req-1");

        assertEquals(50L, seenMin.get());
        assertEquals(800L, seenMax.get());
    }

    @Test
    @DisplayName("B2 累加后超过上限时截断到上限，一分不多")
    void inflate_capsAtMax() {
        coupon.setFaceValue(1900L);
        randomStrategy.setRandom((min, max) -> 800);

        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1");

        assertEquals(2000L, updatedCoupon().getFaceValue());
        assertTrue(result.isReachedMax());
    }

    @Test
    @DisplayName("B6 取到区间下限时面额仍然增加，永不减少")
    void inflate_neverDecreases() {
        randomStrategy.setRandom((min, max) -> min);

        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1");

        assertTrue(result.getAfter().compareTo(result.getBefore()) > 0);
        assertEquals(550L, updatedCoupon().getFaceValue());
    }

    @Test
    @DisplayName("面额已在上限时拒绝，膨胀不可能只增不减")
    void inflate_rejectsAtMax() {
        coupon.setFaceValue(2000L);

        assertThrows(
                BusinessException.class, () -> inflateService.inflate(coupon.getCode(), "req-1"));
        verify(couponMapper, never()).updateById(any());
    }

    // ---------------- B3：次数 ----------------

    @Test
    @DisplayName("每次膨胀次数加一，结果里给出剩余次数")
    void inflate_incrementsCount() {
        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1");

        assertEquals(1, updatedCoupon().getInflateCount());
        assertEquals(1, result.getRemainingTimes(), "可膨 2 次，用了 1 次");
    }

    @Test
    @DisplayName("B3 次数用尽后拒绝")
    void inflate_rejectsWhenExhausted() {
        coupon.setInflateCount(2);

        assertThrows(
                BusinessException.class, () -> inflateService.inflate(coupon.getCode(), "req-1"));
        verify(couponMapper, never()).updateById(any());
    }

    // ---------------- B5：有效期 ----------------

    @Test
    @DisplayName("B5 膨胀后有效期收紧到膨后有效期：原本 7 天，只剩 24 小时")
    void inflate_shortensValidity() {
        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1");

        assertEquals(NOW.plusHours(24), updatedCoupon().getValidTo());
        assertEquals(NOW.plusHours(24), result.getValidTo());
    }

    @Test
    @DisplayName("原有效期比膨后有效期还短时保持原样，膨胀只缩不延")
    void inflate_neverExtendsValidity() {
        coupon.setValidTo(NOW.plusHours(2));

        inflateService.inflate(coupon.getCode(), "req-1");

        assertEquals(NOW.plusHours(2), updatedCoupon().getValidTo());
    }

    // ---------------- 幂等与并发 ----------------

    @Test
    @DisplayName("同一 requestId 重放：返回当前面额，不再膨胀不写流水")
    void inflate_isIdempotentByRequestId() {
        CouponLog earlier = new CouponLog();
        earlier.setAmountBefore(500L);
        earlier.setAmountAfter(800L);
        when(logMapper.selectOne(any())).thenReturn(earlier);
        coupon.setFaceValue(800L);
        coupon.setInflateCount(1);

        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1");

        assertEquals(0, new BigDecimal("8.00").compareTo(result.getAfter()));
        assertEquals(0, new BigDecimal("3.00").compareTo(result.getDelta()), "重放返回上次的增幅");
        verify(couponMapper, never()).updateById(any());
        verify(logMapper, never()).insert(any());
    }

    @Test
    @DisplayName("B4 乐观锁更新失败即被并发抢先，本次拒绝且不写流水")
    void inflate_rejectsOnOptimisticLockFailure() {
        when(couponMapper.updateById(any())).thenReturn(0);

        assertThrows(
                BusinessException.class, () -> inflateService.inflate(coupon.getCode(), "req-1"));
        verify(logMapper, never()).insert(any());
    }

    @Test
    @DisplayName("每次膨胀写一条 INFLATE 流水，记录前后面额与幂等键")
    void inflate_writesLog() {
        inflateService.inflate(coupon.getCode(), "req-1");

        ArgumentCaptor<CouponLog> captor = ArgumentCaptor.forClass(CouponLog.class);
        verify(logMapper).insert(captor.capture());
        CouponLog log = captor.getValue();
        assertEquals(CouponAction.INFLATE, log.getAction());
        assertEquals(500L, log.getAmountBefore());
        assertEquals(800L, log.getAmountAfter());
        assertEquals("INFLATE:req-1", log.getSource());
    }

    // ---------------- CR-4 任务模式 ----------------

    @Test
    @DisplayName("任务模式：完成任务按配置固定涨，不走随机")
    void inflate_taskMode_usesConfiguredIncrement() {
        template.setInflateMode(InflateMode.TASK);
        template.setInflateTaskRules("{\"BROWSE_SHOPS\":200,\"SHARE\":300}");
        randomStrategy.setRandom(
                (min, max) -> {
                    throw new AssertionError("任务模式不该取随机数");
                });

        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1", "SHARE");

        assertEquals(800L, updatedCoupon().getFaceValue(), "5.00 + 3.00");
        assertEquals("SHARE", result.getTaskType());
    }

    @Test
    @DisplayName("任务模式的流水记下任务类型")
    void inflate_taskMode_logsTaskType() {
        template.setInflateMode(InflateMode.TASK);
        template.setInflateTaskRules("{\"SHARE\":300}");

        inflateService.inflate(coupon.getCode(), "req-1", "SHARE");

        ArgumentCaptor<CouponLog> captor = ArgumentCaptor.forClass(CouponLog.class);
        verify(logMapper).insert(captor.capture());
        assertEquals("SHARE", captor.getValue().getTaskType());
    }

    @Test
    @DisplayName("任务模式共用上限截断与有效期收紧")
    void inflate_taskMode_sharesCommonRules() {
        template.setInflateMode(InflateMode.TASK);
        template.setInflateTaskRules("{\"LOGIN_STREAK\":500}");
        coupon.setFaceValue(1800L); // 18 + 5 > 20

        InflateResultVO result = inflateService.inflate(coupon.getCode(), "req-1", "LOGIN_STREAK");

        assertEquals(2000L, updatedCoupon().getFaceValue(), "截断到上限");
        assertTrue(result.isReachedMax());
        assertEquals(NOW.plusHours(24), updatedCoupon().getValidTo(), "有效期同样收紧");
    }

    @Test
    @DisplayName("任务模式缺任务类型返回 400 语义，不动券")
    void inflate_taskMode_requiresTaskType() {
        template.setInflateMode(InflateMode.TASK);
        template.setInflateTaskRules("{\"SHARE\":300}");

        assertThrows(
                elm.common.exception.ParamException.class,
                () -> inflateService.inflate(coupon.getCode(), "req-1", null));
        verify(couponMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("随机模式下传了任务类型也照常随机，不报错")
    void inflate_randomMode_ignoresTaskType() {
        inflateService.inflate(coupon.getCode(), "req-1", "SHARE");

        assertEquals(800L, updatedCoupon().getFaceValue());
    }

    // ---------------- 权限与状态 ----------------

    @Test
    @DisplayName("模板不可膨胀时拒绝")
    void inflate_rejectsNotInflatable() {
        template.setInflatable(false);

        assertThrows(
                BusinessException.class, () -> inflateService.inflate(coupon.getCode(), "req-1"));
    }

    @Test
    @DisplayName("已使用或已过期的券不能膨胀")
    void inflate_rejectsUsedOrExpired() {
        coupon.setStatus(CouponStatus.USED);
        assertThrows(
                BusinessException.class, () -> inflateService.inflate(coupon.getCode(), "req-1"));

        coupon.setStatus(CouponStatus.UNUSED);
        coupon.setValidTo(NOW.minusMinutes(1));
        assertThrows(
                BusinessException.class, () -> inflateService.inflate(coupon.getCode(), "req-2"));

        verify(couponMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("不能膨胀他人的券")
    void inflate_rejectsOtherUsers() {
        coupon.setUserId(OTHER_USER);

        assertThrows(
                ForbiddenException.class, () -> inflateService.inflate(coupon.getCode(), "req-1"));
    }

    @Test
    @DisplayName("券不存在返回 404 语义")
    void inflate_rejectsMissing() {
        when(couponMapper.selectOne(any())).thenReturn(null);

        assertThrows(NotFoundException.class, () -> inflateService.inflate("nope", "req-1"));
    }

    // ---------------- 夹具 ----------------

    private static CouponTemplate inflatable(
            long face, long max, long minStep, long maxStep, int times, int validHours) {
        CouponTemplate t = new CouponTemplate();
        t.setId(11L);
        t.setName("膨胀神券");
        t.setType(CouponType.NO_THRESHOLD);
        t.setFaceValue(face);
        t.setThreshold(0L);
        t.setInflatable(true);
        t.setInflateMax(max);
        t.setInflateMinStep(minStep);
        t.setInflateMaxStep(maxStep);
        t.setInflateTimes(times);
        t.setInflateValidHours(validHours);
        return t;
    }

    private static Coupon coupon(
            CouponTemplate t, long face, int inflateCount, LocalDateTime validTo) {
        Coupon c = new Coupon();
        c.setId(500L);
        c.setCode("INFLATECODE0000000001");
        c.setTemplateId(t.getId());
        c.setUserId(CURRENT_USER);
        c.setFaceValue(face);
        c.setStatus(CouponStatus.UNUSED);
        c.setValidFrom(NOW.minusDays(1));
        c.setValidTo(validTo);
        c.setInflateCount(inflateCount);
        c.setVersion(0);
        return c;
    }

    private Coupon updatedCoupon() {
        ArgumentCaptor<Coupon> captor = ArgumentCaptor.forClass(Coupon.class);
        verify(couponMapper).updateById(captor.capture());
        return captor.getValue();
    }
}
