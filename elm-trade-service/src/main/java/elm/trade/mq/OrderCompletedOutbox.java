package elm.trade.mq;

import elm.common.event.OrderCompletedEvent;

import java.util.List;

public interface OrderCompletedOutbox {
    List<Long> pendingIds();

    OrderCompletedEvent readReady(long id);

    void acknowledge(long id);
}
