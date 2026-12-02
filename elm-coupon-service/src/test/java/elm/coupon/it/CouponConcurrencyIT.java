package elm.coupon.it;

import static org.junit.jupiter.api.Assertions.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.common.UserContext;
import elm.common.exception.BusinessException;
import elm.coupon.constant.CouponAction;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

class CouponConcurrencyIT extends CouponDatabaseFixture {

    @Test
    void limitedStockIsNeverOversold() throws Exception {
        CouponTemplate offer = template(CouponType.NO_THRESHOLD, 500, 0, 5);
        int successes =
                race(20, i -> grants.grantTo(USER + i, offer.getId(), "claim-" + i, "TEST"));

        assertEquals(5, successes);
        assertEquals(0, templates.selectById(offer.getId()).getRemainingStock());
        assertEquals(5, coupons.selectCount(null));
    }

    @Test
    void duplicateEventsAndCompetingRequestsRespectTheUserLimit() throws Exception {
        CouponTemplate offer = template(CouponType.NO_THRESHOLD, 500, 0, 10);
        String requestId = "REGISTER:" + USER + ":" + offer.getId();
        int completed = race(8, i -> grants.grantTo(USER, offer.getId(), requestId, "REGISTER"));
        assertEquals(8, completed);
        assertEquals(1, coupons.selectCount(null));
        assertEquals(1, countLogs(CouponAction.GRANT));
        assertEquals(9, templates.selectById(offer.getId()).getRemainingStock());

        int accepted = race(8, i -> grants.grantTo(USER, offer.getId(), "new-" + i, "CLAIM"));
        assertEquals(0, accepted);
        assertEquals(1, coupons.selectCount(null));
    }

    @Test
    void onlyOneConcurrentOrderCanUseTheCoupon() throws Exception {
        CouponTemplate offer = template(CouponType.NO_THRESHOLD, 500, 0, 10);
        Coupon coupon = grants.claim(offer.getId(), "use");
        int successes = race(2, i -> usage.use(coupon.getCode(), cart(2000), ORDER + i));

        assertEquals(1, successes);
        assertEquals(CouponStatus.USED, coupons.selectById(coupon.getId()).getStatus());
        assertEquals(1, countLogs(CouponAction.USE));
    }

    @Test
    void onlyOneInflationSucceedsAndReplayingDoesNotChangeTheValue() throws Exception {
        CouponTemplate offer = template(CouponType.NO_THRESHOLD, 500, 0, 10);
        offer.setInflatable(true);
        offer.setInflateMax(2000L);
        offer.setInflateMinStep(50L);
        offer.setInflateMaxStep(800L);
        offer.setInflateTimes(1);
        offer.setInflateValidHours(24);
        templates.updateById(offer);
        Coupon coupon = grants.claim(offer.getId(), "grant");

        int successes = race(10, i -> inflations.inflate(coupon.getCode(), "inflate-" + i));
        assertEquals(1, successes);
        CouponLog completed =
                logs.selectOne(
                        new LambdaQueryWrapper<CouponLog>()
                                .eq(CouponLog::getAction, CouponAction.INFLATE));
        String requestId = completed.getSource().substring("INFLATE:".length());
        for (int i = 0; i < 10; i++) {
            inflations.inflate(coupon.getCode(), requestId);
        }
        Coupon stored = coupons.selectById(coupon.getId());
        assertTrue(stored.getFaceValue() > 500 && stored.getFaceValue() <= 1300);
        assertEquals(1, stored.getInflateCount());
        assertEquals(1, countLogs(CouponAction.INFLATE));
    }

    private int countLogs(String action) {
        return logs.selectCount(
                new LambdaQueryWrapper<CouponLog>().eq(CouponLog::getAction, action));
    }

    private int race(int workers, IntConsumer operation) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        try {
            for (int i = 0; i < workers; i++) {
                final int participant = i;
                results.add(
                        pool.submit(
                                () -> {
                                    start.await();
                                    login(USER);
                                    try {
                                        operation.accept(participant);
                                        return true;
                                    } catch (BusinessException rejected) {
                                        return false;
                                    } finally {
                                        UserContext.remove();
                                    }
                                }));
            }
            start.countDown();
            int successes = 0;
            for (Future<Boolean> result : results) {
                if (result.get(30, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            return successes;
        } finally {
            pool.shutdownNow();
        }
    }
}
