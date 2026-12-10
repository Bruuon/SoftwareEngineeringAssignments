package elm.alert.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

class AlertCooldownTrackerTest {
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-10T03:00:00Z"));
    private final AlertCooldownTracker tracker = new AlertCooldownTracker(clock);

    @Test
    void firstFindingIsAllowed() {
        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 60)).isTrue();
    }

    @Test
    void repeatsInsideSilenceWindowAreSuppressed() {
        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 60)).isTrue();
        clock.advance(Duration.ofSeconds(59));

        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 60)).isFalse();
    }

    @Test
    void allowsAgainAfterSilenceWindow() {
        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 60)).isTrue();
        clock.advance(Duration.ofSeconds(60));

        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 60)).isTrue();
    }

    @Test
    void tracksEndpointsOfSameRuleSeparately() {
        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 60)).isTrue();

        assertThat(tracker.allow(1L, "GET /api/v1/shops/{id}", 60)).isTrue();
    }

    @Test
    void zeroSilenceNeverSuppresses() {
        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 0)).isTrue();
        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 0)).isTrue();
    }

    @Test
    void evictsStaleEntriesOnceTrackedKeysExceedTheLimit() {
        for (int i = 0; i < 10_001; i++) {
            tracker.allow(1L, "GET /api/v1/shops/" + i, 60);
        }
        clock.advance(Duration.ofSeconds(3_601));

        assertThat(tracker.allow(1L, "GET /api/v1/orders/{id}", 60)).isTrue();
    }

    private static final class MutableClock extends Clock {
        private final ZoneId zone = ZoneOffset.UTC;
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
