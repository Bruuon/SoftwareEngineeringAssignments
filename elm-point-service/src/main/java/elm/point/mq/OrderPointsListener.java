package elm.point.mq;

import elm.common.event.OrderCompletedEvent;
import org.springframework.stereotype.Component;

@Component
public class OrderPointsListener {
    public void onMessage(OrderCompletedEvent event) {}
}
