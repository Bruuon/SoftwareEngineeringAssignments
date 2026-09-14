package elm.coupon.inflate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.coupon.constant.InflateMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponLogMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** CR-4 膨胀模式策略。随机 / 任务各自只管"涨多少"，共同规则在服务层 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("膨胀策略 InflateStrategy")
class InflateStrategyTest {

    @Mock
    private CouponLogMapper logMapper;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), CouponLog.class);
    }

    @Nested
    @DisplayName("随机模式")
    class Random {

        @Test
        @DisplayName("在模板配置的区间内取随机值")
        void drawsWithinConfiguredRange() {
            RandomInflateStrategy strategy = new RandomInflateStrategy();
            strategy.setRandom((min, max) -> {
                assertEquals(50, min);
                assertEquals(800, max);
                return 300;
            });

            assertEquals(300, strategy.increment(randomTemplate(), coupon(), null));
        }

        @Test
        @DisplayName("随机模式忽略 taskType")
        void ignoresTaskType() {
            RandomInflateStrategy strategy = new RandomInflateStrategy();
            strategy.setRandom((min, max) -> 100);

            assertEquals(100, strategy.increment(randomTemplate(), coupon(), "SHARE"));
        }
    }

    @Nested
    @DisplayName("任务模式")
    class Task {

        @Test
        @DisplayName("完成任务得到该任务配置的固定增幅")
        void returnsConfiguredIncrement() {
            when(logMapper.selectCount(any())).thenReturn(0);
            TaskInflateStrategy strategy = new TaskInflateStrategy(logMapper);

            assertEquals(200, strategy.increment(taskTemplate(), coupon(), "BROWSE_SHOPS"));
            assertEquals(300, strategy.increment(taskTemplate(), coupon(), "SHARE"));
            assertEquals(500, strategy.increment(taskTemplate(), coupon(), "LOGIN_STREAK"));
        }

        @Test
        @DisplayName("缺 taskType 拒绝")
        void requiresTaskType() {
            TaskInflateStrategy strategy = new TaskInflateStrategy(logMapper);

            assertThrows(ParamException.class, () -> strategy.increment(taskTemplate(), coupon(), null));
            assertThrows(ParamException.class, () -> strategy.increment(taskTemplate(), coupon(), " "));
        }

        @Test
        @DisplayName("不在配置里的任务拒绝")
        void rejectsUnknownTask() {
            TaskInflateStrategy strategy = new TaskInflateStrategy(logMapper);

            ParamException ex = assertThrows(ParamException.class,
                    () -> strategy.increment(taskTemplate(), coupon(), "WRITE_REVIEW"));
            assertTrue(ex.getMessage().contains("WRITE_REVIEW"));
        }

        @Test
        @DisplayName("同一任务在同一张券上只能用一次")
        void rejectsReusedTask() {
            when(logMapper.selectCount(any())).thenReturn(1);
            TaskInflateStrategy strategy = new TaskInflateStrategy(logMapper);

            assertThrows(BusinessException.class, () -> strategy.increment(taskTemplate(), coupon(), "SHARE"));
        }
    }

    @Nested
    @DisplayName("注册表")
    class Registry {

        @Test
        @DisplayName("按模式分发")
        void resolvesByMode() {
            InflateStrategyRegistry registry = new InflateStrategyRegistry(Arrays.asList(
                    new RandomInflateStrategy(), new TaskInflateStrategy(logMapper)));

            assertEquals(InflateMode.RANDOM, registry.forMode(InflateMode.RANDOM).mode());
            assertEquals(InflateMode.TASK, registry.forMode(InflateMode.TASK).mode());
        }

        @Test
        @DisplayName("没有实现的模式抛异常")
        void rejectsUnknownMode() {
            InflateStrategyRegistry registry = new InflateStrategyRegistry(
                    Collections.singletonList(new RandomInflateStrategy()));

            assertThrows(IllegalStateException.class, () -> registry.forMode(InflateMode.TASK));
        }
    }

    // ---------------- 夹具 ----------------

    static CouponTemplate randomTemplate() {
        CouponTemplate t = new CouponTemplate();
        t.setId(11L);
        t.setInflatable(true);
        t.setInflateMode(InflateMode.RANDOM);
        t.setInflateMinStep(50L);
        t.setInflateMaxStep(800L);
        return t;
    }

    static CouponTemplate taskTemplate() {
        CouponTemplate t = new CouponTemplate();
        t.setId(12L);
        t.setInflatable(true);
        t.setInflateMode(InflateMode.TASK);
        t.setInflateTaskRules("{\"BROWSE_SHOPS\":200,\"SHARE\":300,\"LOGIN_STREAK\":500}");
        return t;
    }

    static Coupon coupon() {
        Coupon c = new Coupon();
        c.setId(500L);
        c.setCode("CODE");
        return c;
    }
}
