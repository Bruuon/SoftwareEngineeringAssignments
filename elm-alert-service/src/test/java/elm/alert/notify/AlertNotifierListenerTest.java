package elm.alert.notify;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import elm.alert.entity.AlertEvent;
import elm.alert.service.AlertEventService;

import org.junit.jupiter.api.Test;

class AlertNotifierListenerTest {
    private final SuppressionChain chain = mock(SuppressionChain.class);
    private final NotificationDispatcher dispatcher = mock(NotificationDispatcher.class);
    private final AlertEventService events = mock(AlertEventService.class);
    private final AlertNotifierListener listener = new AlertNotifierListener(chain, dispatcher, events);

    @Test
    void dispatchesAndMarksEventNotified() {
        AlertEvent event = event();
        when(chain.suppressed(event)).thenReturn(false);
        when(dispatcher.dispatch(event)).thenReturn(true);

        listener.onAlert(event);

        verify(events).markNotified(9L);
    }

    @Test
    void suppressionSkipsDispatchAndKeepsEventUnnotified() {
        AlertEvent event = event();
        when(chain.suppressed(event)).thenReturn(true);

        listener.onAlert(event);

        verifyNoInteractions(dispatcher, events);
    }

    private static AlertEvent event() {
        AlertEvent event = new AlertEvent();
        event.setId(9L);
        event.setChannels("LOG");
        return event;
    }
}
