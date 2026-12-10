package elm.alert.notify;

import elm.alert.entity.AlertEvent;
import elm.alert.service.AlertEventService;

import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 观察者：收到告警事件后先落库，保证后续通知环节拿到事件 id。 */
@Component
public class AlertEventRecorderListener {
    private final AlertEventService events;

    public AlertEventRecorderListener(AlertEventService events) {
        this.events = events;
    }

    @Order(0)
    @EventListener
    public void onAlert(AlertEvent event) {
        if (event.getId() == null) {
            events.persist(event);
        }
    }
}
