package elm.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

class SlidingWindowRateLimiterTest {
    @Test
    void keepsRecentRequestsAcrossSecondBoundariesAndReleasesEachSlotOnTime() {
        AtomicLong now = new AtomicLong(TimeUnit.MILLISECONDS.toNanos(990));
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(2, now::get);

        assertTrue(limiter.tryAcquire());
        now.set(TimeUnit.MILLISECONDS.toNanos(1000));
        assertTrue(limiter.tryAcquire());
        now.set(TimeUnit.MILLISECONDS.toNanos(1989));
        assertFalse(limiter.tryAcquire());
        now.set(TimeUnit.MILLISECONDS.toNanos(1990));
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());
        now.set(TimeUnit.MILLISECONDS.toNanos(2000));
        assertTrue(limiter.tryAcquire());
    }

    @Test
    void enforcesOneSharedQuotaUnderConcurrency() throws Exception {
        int requestCount = 20;
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(3, () -> 0L);
        var executor = Executors.newFixedThreadPool(requestCount);
        var ready = new CountDownLatch(requestCount);
        var start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> decisions = new ArrayList<>();
            for (int i = 0; i < requestCount; i++) {
                decisions.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return limiter.tryAcquire();
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            int admitted = 0;
            for (Future<Boolean> decision : decisions) {
                if (decision.get(5, TimeUnit.SECONDS)) {
                    admitted++;
                }
            }
            assertEquals(3, admitted);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsNonPositiveThreshold() {
        assertThrows(IllegalArgumentException.class, () -> new SlidingWindowRateLimiter(0, () -> 0L));
    }
}
