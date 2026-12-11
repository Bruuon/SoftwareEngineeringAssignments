package elm.gateway;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

final class SlidingWindowRateLimiter {
    private static final long WINDOW_NANOS = TimeUnit.SECONDS.toNanos(1);

    private final int requestsPerSecond;
    private final LongSupplier nanoTime;
    private final Deque<Long> admittedAt = new ArrayDeque<>();

    SlidingWindowRateLimiter(int requestsPerSecond, LongSupplier nanoTime) {
        if (requestsPerSecond < 1) {
            throw new IllegalArgumentException("elm.rate-limit.requests-per-second must be positive");
        }
        this.requestsPerSecond = requestsPerSecond;
        this.nanoTime = nanoTime;
    }

    synchronized boolean tryAcquire() {
        long now = nanoTime.getAsLong();
        while (!admittedAt.isEmpty() && now - admittedAt.getFirst() >= WINDOW_NANOS) {
            admittedAt.removeFirst();
        }
        if (admittedAt.size() >= requestsPerSecond) {
            return false;
        }
        admittedAt.addLast(now);
        return true;
    }
}
