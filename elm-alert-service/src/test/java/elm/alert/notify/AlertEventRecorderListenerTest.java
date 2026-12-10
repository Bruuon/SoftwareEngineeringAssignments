package elm.alert.notify;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import elm.alert.entity.AlertEvent;
import elm.alert.service.AlertEventService;

import org.junit.jupiter.api.Test;

class AlertEventRecorderListenerTest {
    private final AlertEventService events = mock(AlertEventService.class);
    private final AlertEventRecorderListener listener = new AlertEventRecorderListener(events);

    @Test
    void persistsEventThatIsNotYetStored() {
        AlertEvent event = new AlertEvent();
        event.setRuleId(7L);

        listener.onAlert(event);

        verify(events).persist(event);
    }

    @Test
    void skipsEventAlreadyPersisted() {
        AlertEvent event = new AlertEvent();
        event.setId(3L);

        listener.onAlert(event);

        verifyNoInteractions(events);
    }
}
