package elm.alert.notify;

import elm.alert.entity.AlertEvent;
import elm.alert.service.AlertEventService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 观察者：落库之后再决定要不要推送，先经过抑制链再分发给渠道。 */
@Component
public class AlertNotifierListener {
    private static final Logger LOG = LoggerFactory.getLogger(AlertNotifierListener.class);

    private final SuppressionChain chain;
    private final NotificationDispatcher dispatcher;
    private final AlertEventService events;

    public AlertNotifierListener(
            SuppressionChain chain,
            NotificationDispatcher dispatcher,
            AlertEventService events) {
        this.chain = chain;
        this.dispatcher = dispatcher;
        this.events = events;
    }

    @Order(10)
    @EventListener
    public void onAlert(AlertEvent event) {
        if (chain.suppressed(event)) {
            LOG.debug("告警 {} 处于抑制状态，仅落库", event.getId());
            return;
        }
        if (dispatcher.dispatch(event) && event.getId() != null) {
            events.markNotified(event.getId());
        }
    }
}
