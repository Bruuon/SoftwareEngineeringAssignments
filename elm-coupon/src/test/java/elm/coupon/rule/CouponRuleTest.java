package elm.coupon.rule;

import elm.coupon.constant.CouponType;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 四种类型的优惠算法，全是纯函数，直接 new 出来测。
 * 所有金额为分。验收 §8.3 的 C1/C3/C4 落在这里。
 */
@DisplayName("红包优惠规则 CouponRule")
class CouponRuleTest {

    @Nested
    @DisplayName("T1 无门槛")
    class NoThreshold {

        private final CouponRule rule = new NoThresholdRule();

        @Test
        @DisplayName("直接减面额")
        void discountsFaceValue() {
            Evaluation e = rule.evaluate(template(CouponType.NO_THRESHOLD, 0), 500, order(3000));
            assertTrue(e.isUsable());
            assertEquals(500, e.getDiscount());
        }

        @Test
        @DisplayName("面额超过商品总额时只减到 0，不倒找")
        void capsAtItemsTotal() {
            Evaluation e = rule.evaluate(template(CouponType.NO_THRESHOLD, 0), 2000, order(1500));
            assertTrue(e.isUsable());
            assertEquals(1500, e.getDiscount(), "20 元券买 15 元的东西，优惠 15 元，实付 0");
        }
    }

    @Nested
    @DisplayName("T2 满减")
    class FullReduction {

        private final CouponRule rule = new FullReductionRule();

        @Test
        @DisplayName("未达门槛不可用，并告诉用户还差多少")
        void rejectsBelowThreshold() {
            Evaluation e = rule.evaluate(template(CouponType.FULL_REDUCTION, 3000), 1200, order(2800));
            assertFalse(e.isUsable());
            assertTrue(e.getReason().contains("还差"), "原因要能直接展示：" + e.getReason());
            assertTrue(e.getReason().contains("2"), "28 元差 2 元：" + e.getReason());
        }

        @Test
        @DisplayName("恰好等于门槛即可用")
        void appliesAtThreshold() {
            Evaluation e = rule.evaluate(template(CouponType.FULL_REDUCTION, 3000), 1200, order(3000));
            assertTrue(e.isUsable());
            assertEquals(1200, e.getDiscount());
        }

        @Test
        @DisplayName("优惠不超过商品总额")
        void capsAtItemsTotal() {
            Evaluation e = rule.evaluate(template(CouponType.FULL_REDUCTION, 1000), 5000, order(1000));
            assertEquals(1000, e.getDiscount());
        }
    }

    @Nested
    @DisplayName("T3 折扣")
    class Discount {

        private final CouponRule rule = new DiscountRule();

        @Test
        @DisplayName("按折扣率计算：80 元打 8 折优惠 16 元")
        void appliesRate() {
            Evaluation e = rule.evaluate(discountTemplate(2000, 80, 100000), 0, order(8000));
            assertTrue(e.isUsable());
            assertEquals(1600, e.getDiscount());
        }

        @Test
        @DisplayName("受封顶约束：80 元打 8 折封顶 10 元，优惠 10 而非 16")
        void capsAtMaxDiscount() {
            Evaluation e = rule.evaluate(discountTemplate(2000, 80, 1000), 0, order(8000));
            assertEquals(1000, e.getDiscount());
        }

        @Test
        @DisplayName("出现小数时向下取整到分，让利归用户")
        void floorsToCent() {
            // 33.33 × 20% = 6.666 → 6.66，不是 6.67
            Evaluation e = rule.evaluate(discountTemplate(0, 80, 100000), 0, order(3333));
            assertEquals(666, e.getDiscount());
        }

        @Test
        @DisplayName("未达门槛不可用")
        void rejectsBelowThreshold() {
            Evaluation e = rule.evaluate(discountTemplate(2000, 80, 1000), 0, order(1999));
            assertFalse(e.isUsable());
        }
    }

    @Nested
    @DisplayName("T4 品类")
    class Category {

        private final CouponRule rule = new CategoryRule();

        @Test
        @DisplayName("只以指定分类的商品行合计为基数")
        void usesOnlyMatchingLines() {
            CouponTemplate t = template(CouponType.CATEGORY, 1500);
            t.setCategoryId(9L);
            OrderSnapshot order = new OrderSnapshot(7L, 4000, Arrays.asList(
                    new OrderSnapshot.Line(9L, 1800),
                    new OrderSnapshot.Line(3L, 2200)));

            Evaluation e = rule.evaluate(t, 600, order);

            assertTrue(e.isUsable(), "饮品行 18 元 ≥ 门槛 15 元");
            assertEquals(600, e.getDiscount());
        }

        @Test
        @DisplayName("品类基数未达门槛不可用，即使订单总额够")
        void rejectsBelowThresholdOnCategoryBase() {
            CouponTemplate t = template(CouponType.CATEGORY, 1500);
            t.setCategoryId(9L);
            OrderSnapshot order = new OrderSnapshot(7L, 4000, Arrays.asList(
                    new OrderSnapshot.Line(9L, 1000),
                    new OrderSnapshot.Line(3L, 3000)));

            assertFalse(rule.evaluate(t, 600, order).isUsable());
        }

        @Test
        @DisplayName("订单里没有该品类商品时不可用并说明")
        void rejectsWhenNoMatchingLine() {
            CouponTemplate t = template(CouponType.CATEGORY, 0);
            t.setCategoryId(9L);
            OrderSnapshot order = new OrderSnapshot(7L, 4000,
                    Collections.singletonList(new OrderSnapshot.Line(3L, 4000)));

            Evaluation e = rule.evaluate(t, 600, order);

            assertFalse(e.isUsable());
            assertTrue(e.getReason().contains("品类"));
        }

        @Test
        @DisplayName("优惠不超过该品类的合计金额")
        void capsAtCategoryBase() {
            CouponTemplate t = template(CouponType.CATEGORY, 0);
            t.setCategoryId(9L);
            OrderSnapshot order = new OrderSnapshot(7L, 4000, Arrays.asList(
                    new OrderSnapshot.Line(9L, 500),
                    new OrderSnapshot.Line(3L, 3500)));

            assertEquals(500, rule.evaluate(t, 600, order).getDiscount());
        }
    }

    @Nested
    @DisplayName("T5 免配送费（CR-2）")
    class FreeDelivery {

        private final CouponRule rule = new FreeDeliveryRule();

        @Test
        @DisplayName("面额为 0 表示配送费全免，优惠作用于配送费")
        void waivesWholeFeeWhenFaceValueZero() {
            Evaluation e = rule.evaluate(template(CouponType.FREE_DELIVERY, 0), 0, orderWithFee(3000, 300));
            assertTrue(e.isUsable());
            assertEquals(300, e.getDiscount());
            assertEquals(Evaluation.Target.DELIVERY, e.getTarget());
        }

        @Test
        @DisplayName("有面额时最多减面额")
        void capsAtFaceValue() {
            Evaluation e = rule.evaluate(template(CouponType.FREE_DELIVERY, 0), 200, orderWithFee(3000, 500));
            assertEquals(200, e.getDiscount());
        }

        @Test
        @DisplayName("面额超过配送费时只减到配送费，不倒找")
        void capsAtFee() {
            Evaluation e = rule.evaluate(template(CouponType.FREE_DELIVERY, 0), 500, orderWithFee(3000, 200));
            assertEquals(200, e.getDiscount());
        }

        @Test
        @DisplayName("本单没有配送费时不可用并说明")
        void rejectsWhenNoDeliveryFee() {
            Evaluation e = rule.evaluate(template(CouponType.FREE_DELIVERY, 0), 0, orderWithFee(3000, 0));
            assertFalse(e.isUsable());
            assertTrue(e.getReason().contains("配送费"));
        }

        @Test
        @DisplayName("门槛按商品金额算：满 20 免运费，商品 15 元不可用")
        void rejectsBelowThreshold() {
            Evaluation e = rule.evaluate(template(CouponType.FREE_DELIVERY, 2000), 0, orderWithFee(1500, 300));
            assertFalse(e.isUsable());
            assertTrue(e.getReason().contains("还差"));
        }

        @Test
        @DisplayName("现有四种规则的评估结果作用于商品金额，不受新类型影响")
        void existingRulesTargetItems() {
            assertEquals(Evaluation.Target.ITEMS,
                    new NoThresholdRule().evaluate(template(CouponType.NO_THRESHOLD, 0), 500, orderWithFee(3000, 300)).getTarget());
            assertEquals(Evaluation.Target.ITEMS,
                    new FullReductionRule().evaluate(template(CouponType.FULL_REDUCTION, 0), 500, orderWithFee(3000, 300)).getTarget());
        }
    }

    @Nested
    @DisplayName("注册表")
    class Registry {

        @Test
        @DisplayName("按类型分发到对应规则")
        void resolvesEachType() {
            CouponRuleRegistry registry = new CouponRuleRegistry(Arrays.asList(
                    new NoThresholdRule(), new FullReductionRule(), new DiscountRule(), new CategoryRule(),
                    new FreeDeliveryRule()));

            assertEquals(CouponType.NO_THRESHOLD, registry.forType(CouponType.NO_THRESHOLD).type());
            assertEquals(CouponType.DISCOUNT, registry.forType(CouponType.DISCOUNT).type());
            assertEquals(CouponType.FREE_DELIVERY, registry.forType(CouponType.FREE_DELIVERY).type());
        }

        @Test
        @DisplayName("没有实现的类型抛异常，而不是静默不优惠")
        void rejectsUnknownType() {
            CouponRuleRegistry registry = new CouponRuleRegistry(Collections.singletonList(new NoThresholdRule()));

            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> registry.forType(CouponType.DISCOUNT));
        }
    }

    // ---------------- 夹具 ----------------

    static CouponTemplate template(int type, long threshold) {
        CouponTemplate t = new CouponTemplate();
        t.setType(type);
        t.setThreshold(threshold);
        return t;
    }

    static CouponTemplate discountTemplate(long threshold, int rate, long maxDiscount) {
        CouponTemplate t = template(CouponType.DISCOUNT, threshold);
        t.setDiscountRate(rate);
        t.setMaxDiscount(maxDiscount);
        return t;
    }

    static OrderSnapshot order(long itemsTotal) {
        return new OrderSnapshot(7L, itemsTotal,
                Collections.singletonList(new OrderSnapshot.Line(1L, itemsTotal)));
    }

    static OrderSnapshot orderWithFee(long itemsTotal, long deliveryFee) {
        OrderSnapshot o = order(itemsTotal);
        o.setDeliveryFee(deliveryFee);
        return o;
    }
}
