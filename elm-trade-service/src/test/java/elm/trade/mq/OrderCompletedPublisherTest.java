package elm.trade.mq;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import elm.common.event.OrderCompletedEvent;

import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.Test;

import java.util.List;

class OrderCompletedPublisherTest {

    private final OrderCompletedOutbox outbox = mock(OrderCompletedOutbox.class);
    private final RocketMQTemplate broker = mock(RocketMQTemplate.class);
    private final OrderCompletedPublisher publisher = new OrderCompletedPublisher(outbox, broker);
    private final OrderCompletedEvent event = new OrderCompletedEvent("ORD-1", 1L, 1000L, "2026-12-12T12:00");

    @Test
    void acknowledgesOnlyAfterTheBrokerConfirmsSuccessfulDelivery() {
        when(outbox.pendingIds()).thenReturn(List.of(1L));
        when(outbox.readReady(1L)).thenReturn(event);
        when(broker.syncSend(OrderCompletedEvent.TOPIC, event))
                .thenReturn(result(SendStatus.FLUSH_DISK_TIMEOUT), result(SendStatus.SEND_OK));

        publisher.publishPending();
        verify(outbox, never()).acknowledge(1L);

        publisher.publishPending();
        verify(outbox).acknowledge(1L);
    }

    @Test
    void doesNotSendAnOutboxEntryThatDisappearedBeforeTheLockWasAcquired() {
        when(outbox.pendingIds()).thenReturn(List.of(1L));

        publisher.publishPending();

        verify(outbox).readReady(1L);
        verifyNoInteractions(broker);
        verify(outbox, never()).acknowledge(1L);
    }

    private static SendResult result(SendStatus status) {
        SendResult result = new SendResult();
        result.setSendStatus(status);
        return result;
    }
}
