package elm.point.mq;

import elm.common.event.OrderCompletedEvent;
import elm.point.service.PointAwardService;

import lombok.RequiredArgsConstructor;

import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@RocketMQMessageListener(
        topic = OrderCompletedEvent.TOPIC,
        consumerGroup = "elm-point-order-completed")
public class OrderPointsListener implements RocketMQListener<OrderCompletedEvent> {

    private final PointAwardService awards;

    @Override
    public void onMessage(OrderCompletedEvent event) {
        awards.awardCompletedOrder(event);
    }
}
