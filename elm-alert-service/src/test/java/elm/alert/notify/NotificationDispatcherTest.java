package elm.alert.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.alert.entity.AlertEvent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

class NotificationDispatcherTest {
    private final AlertNotificationChannel log = mock(AlertNotificationChannel.class);
    private final AlertNotificationChannel webhook = mock(AlertNotificationChannel.class);
    private NotificationDispatcher dispatcher;

    @BeforeEach
    void wire() {
        when(log.name()).thenReturn("LOG");
        when(webhook.name()).thenReturn("WEBHOOK");
        dispatcher = new NotificationDispatcher(new NotificationChannelRegistry(List.of(log, webhook)));
    }

    @Test
    void sendsOnlyThroughConfiguredChannels() {
        when(log.configured()).thenReturn(true);
        when(webhook.configured()).thenReturn(false);
        AlertEvent event = event("LOG,WEBHOOK");

        assertThat(dispatcher.dispatch(event)).isTrue();

        verify(log).send(event);
        verify(webhook, never()).send(any());
    }

    @Test
    void reportsFailureWhenNothingWasDelivered() {
        when(log.configured()).thenReturn(false);
        when(webhook.configured()).thenReturn(false);

        assertThat(dispatcher.dispatch(event("LOG,WEBHOOK"))).isFalse();
        verify(log, never()).send(any());
        verify(webhook, never()).send(any());
    }

    @Test
    void ignoresChannelNamesWithoutImplementation() {
        assertThat(dispatcher.dispatch(event("SMS"))).isFalse();
        verify(log, never()).send(any());
    }

    @Test
    void rejectsNullEventOrBlankChannels() {
        assertThat(dispatcher.dispatch(null)).isFalse();
        assertThat(dispatcher.dispatch(event(" "))).isFalse();
    }

    @Test
    void keepsDeliveringWhenOneChannelThrows() {
        when(log.configured()).thenReturn(true);
        when(webhook.configured()).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("webhook 超时"))
                .when(webhook)
                .send(any());
        AlertEvent event = event("WEBHOOK,LOG");

        assertThat(dispatcher.dispatch(event)).isTrue();

        verify(webhook).send(event);
        verify(log).send(event);
    }

    static AlertEvent event(String channels) {
        AlertEvent event = new AlertEvent();
        event.setId(9L);
        event.setSeverity("WARNING");
        event.setChannels(channels);
        event.setMessage("GET /api/v1/shops 最近 60 秒错误率为 9.00%");
        return event;
    }
}
