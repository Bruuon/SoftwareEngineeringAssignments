package elm.trade.mq;

import elm.common.event.OrderCreatedEvent;
import elm.trade.service.impl.OrderAsyncWriter;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 订单创建事件消费者：异步落库。失败由 RocketMQ 重试，重复消息由订单号幂等。 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "elm.order-async.consumer.enabled", matchIfMissing = true)
@RocketMQMessageListener(
        topic = OrderCreatedEvent.TOPIC,
        consumerGroup = "elm-trade-order-created")
public class OrderCreatedListener implements RocketMQListener<OrderCreatedEvent> {

    private final OrderAsyncWriter writer;

    @Override
    public void onMessage(OrderCreatedEvent event) {
        writer.persist(event);
    }
}
