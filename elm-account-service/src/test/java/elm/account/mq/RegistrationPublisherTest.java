package elm.account.mq;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import elm.account.mapper.RegistrationOutboxMapper;
import elm.common.event.UserRegisteredEvent;

import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

class RegistrationPublisherTest {

    private final RegistrationOutboxMapper outbox = mock(RegistrationOutboxMapper.class);
    private final RocketMQTemplate broker = mock(RocketMQTemplate.class);
    private final RegistrationPublisher publisher = new RegistrationPublisher(outbox, broker);

    @BeforeEach
    void enqueueRegistration() {
        when(outbox.nextBatch()).thenReturn(List.of(5L));
    }

    @Test
    void acknowledgesOnlyAfterTheBrokerConfirmsDelivery() {
        SendResult response = new SendResult();
        response.setSendStatus(SendStatus.SEND_OK);
        when(broker.syncSend(eq(UserRegisteredEvent.TOPIC), any(UserRegisteredEvent.class)))
                .thenReturn(response);

        publisher.publishPending();

        ArgumentCaptor<UserRegisteredEvent> sent =
                ArgumentCaptor.forClass(UserRegisteredEvent.class);
        verify(broker).syncSend(eq(UserRegisteredEvent.TOPIC), sent.capture());
        assertEquals(5L, sent.getValue().getUserId());
        verify(outbox).acknowledge(5L);
    }

    @Test
    void connectionFailureRetainsTheRegistrationForTheNextPoll() {
        when(broker.syncSend(eq(UserRegisteredEvent.TOPIC), any(UserRegisteredEvent.class)))
                .thenThrow(new IllegalStateException("broker unavailable"));
        publisher.publishPending();
        verify(outbox, never()).acknowledge(any());
    }

    @Test
    void uncertainBrokerReceiptRetainsTheRegistrationForRetry() {
        SendResult response = new SendResult();
        response.setSendStatus(SendStatus.FLUSH_DISK_TIMEOUT);
        when(broker.syncSend(eq(UserRegisteredEvent.TOPIC), any(UserRegisteredEvent.class)))
                .thenReturn(response);
        publisher.publishPending();
        verify(outbox, never()).acknowledge(any());
    }
}
