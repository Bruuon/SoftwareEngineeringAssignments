package elm.alert.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import elm.alert.entity.AlertEvent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

class SuppressionLinksTest {
    private final AlertNotificationChannel log = mock(AlertNotificationChannel.class);
    private final AlertNotificationChannel webhook = mock(AlertNotificationChannel.class);
    private NotificationChannelRegistry registry;

    @BeforeEach
    void wire() {
        when(log.name()).thenReturn("LOG");
        when(webhook.name()).thenReturn("WEBHOOK");
        registry = new NotificationChannelRegistry(List.of(log, webhook));
    }

    @Test
    void quietHoursBlockNotificationsAcrossMidnight() {
        QuietHoursLink link = new QuietHoursLink(clockAt("2026-12-10T23:30:00Z"), "23:00-07:00");

        assertThat(link.suppressed(event("LOG"))).isTrue();
    }

    @Test
    void quietHoursPassOutsideTheWindow() {
        QuietHoursLink link = new QuietHoursLink(clockAt("2026-12-10T12:00:00Z"), "23:00-07:00");

        assertThat(link.suppressed(event("LOG"))).isFalse();
    }

    @Test
    void blankQuietHoursNeverSuppress() {
        QuietHoursLink link = new QuietHoursLink(clockAt("2026-12-10T23:30:00Z"), "");

        assertThat(link.suppressed(event("LOG"))).isFalse();
    }

    @Test
    void malformedQuietHoursNeverSuppress() {
        assertThat(
                        new QuietHoursLink(clockAt("2026-12-10T23:30:00Z"), "23:00")
                                .suppressed(event("LOG")))
                .isFalse();
        assertThat(
                        new QuietHoursLink(clockAt("2026-12-10T23:30:00Z"), "ab:cd-ef:gh")
                                .suppressed(event("LOG")))
                .isFalse();
    }

    @Test
    void equalBoundsDisableQuietHours() {
        QuietHoursLink link = new QuietHoursLink(clockAt("2026-12-10T08:00:00Z"), "08:00-08:00");

        assertThat(link.suppressed(event("LOG"))).isFalse();
    }

    @Test
    void daytimeWindowOnlySuppressesInsideIt() {
        assertThat(
                        new QuietHoursLink(clockAt("2026-12-10T13:00:00Z"), "12:00-14:00")
                                .suppressed(event("LOG")))
                .isTrue();
        assertThat(
                        new QuietHoursLink(clockAt("2026-12-10T15:00:00Z"), "12:00-14:00")
                                .suppressed(event("LOG")))
                .isFalse();
    }

    @Test
    void channelLinkSuppressesWhenNoChannelIsConfigured() {
        when(log.configured()).thenReturn(false);
        when(webhook.configured()).thenReturn(false);
        ChannelAvailableLink link = new ChannelAvailableLink(registry);

        assertThat(link.suppressed(event("LOG,WEBHOOK"))).isTrue();
    }

    @Test
    void channelLinkSuppressesWhenChannelsAreMissing() {
        ChannelAvailableLink link = new ChannelAvailableLink(registry);

        assertThat(link.suppressed(event(null))).isTrue();
    }

    @Test
    void channelLinkPassesWhenAnyChannelIsConfigured() {
        when(log.configured()).thenReturn(true);
        ChannelAvailableLink link = new ChannelAvailableLink(registry);

        assertThat(link.suppressed(event("LOG"))).isFalse();
    }

    @Test
    void chainStopsAtTheFirstBlockingLink() {
        when(log.configured()).thenReturn(true);
        SuppressionChain quietThenChannels =
                new SuppressionChain(
                        List.of(
                                new QuietHoursLink(clockAt("2026-12-10T23:30:00Z"), "23:00-07:00"),
                                new ChannelAvailableLink(registry)));
        SuppressionChain daytime =
                new SuppressionChain(
                        List.of(
                                new QuietHoursLink(clockAt("2026-12-10T12:00:00Z"), "23:00-07:00"),
                                new ChannelAvailableLink(registry)));

        assertThat(quietThenChannels.suppressed(event("LOG"))).isTrue();
        assertThat(daytime.suppressed(event("LOG"))).isFalse();
    }

    private static Clock clockAt(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    static AlertEvent event(String channels) {
        AlertEvent event = new AlertEvent();
        event.setId(1L);
        event.setSeverity("WARNING");
        event.setChannels(channels);
        return event;
    }
}
