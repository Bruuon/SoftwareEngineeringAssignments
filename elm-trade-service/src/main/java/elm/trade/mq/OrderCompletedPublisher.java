package elm.trade.mq;

import lombok.RequiredArgsConstructor;

import org.apache.rocketmq.spring.core.RocketMQTemplate;

@RequiredArgsConstructor
public class OrderCompletedPublisher {
    private final OrderCompletedOutbox outbox;
    private final RocketMQTemplate broker;

    public void publishPending() {}
}
