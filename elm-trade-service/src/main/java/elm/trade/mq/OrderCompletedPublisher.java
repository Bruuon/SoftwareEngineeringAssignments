package elm.trade.mq;

import elm.common.event.OrderCompletedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "elm.order-completed.publisher.enabled", matchIfMissing = true)
@Slf4j
@RequiredArgsConstructor
public class OrderCompletedPublisher {

    private final OrderCompletedOutbox outbox;
    private final RocketMQTemplate broker;

    @Scheduled(fixedDelayString = "${elm.order-completed.publisher.delay-ms:1000}")
    public void publishPending() {
        for (long id : outbox.pendingIds()) {
            try {
                OrderCompletedEvent event = outbox.readReady(id);
                if (event == null) {
                    continue;
                }
                if (broker.syncSend(OrderCompletedEvent.TOPIC, event).getSendStatus() == SendStatus.SEND_OK) {
                    outbox.acknowledge(id);
                } else {
                    log.warn("订单完成消息等待重发 outboxId={}", id);
                }
            } catch (RuntimeException ex) {
                log.warn("订单完成消息等待重发 outboxId={}", id, ex);
            }
        }
    }
}
