package elm.trade.mq;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.common.event.OrderCreatedEvent;
import elm.common.exception.BusinessException;
import elm.trade.service.impl.OrderAsyncWriter;

import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** 事件投递：生产走 RocketMQ，测试可切换为同步执行消费者。 */
@DisplayName("订单创建事件投递")
class OrderCreatedPublisherTest {

    private final OrderCreatedEvent event = event();

    private static OrderCreatedEvent event() {
        OrderCreatedEvent event = new OrderCreatedEvent();
        event.setOrderId(60L);
        event.setOrderNo("ORD-1");
        event.setUserId(1L);
        event.setReservationId("r1");
        return event;
    }

    @Test
    @DisplayName("MQ 发送成功才视为下单成功")
    void publish_sendsToBroker() {
        RocketMQTemplate broker = mock(RocketMQTemplate.class);
        SendResult result = mock(SendResult.class);
        when(result.getSendStatus()).thenReturn(SendStatus.SEND_OK);
        when(broker.syncSend(eq(OrderCreatedEvent.TOPIC), any(OrderCreatedEvent.class)))
                .thenReturn(result);
        OrderAsyncWriter writer = mock(OrderAsyncWriter.class);

        new OrderCreatedPublisher(provider(broker), writer, "mq").publish(event);

        verify(broker).syncSend(OrderCreatedEvent.TOPIC, event);
        verify(writer, never()).persist(any());
    }

    @Test
    @DisplayName("MQ 发送失败抛业务异常，由调用方回滚预扣")
    void publish_whenBrokerFails_throws() {
        RocketMQTemplate broker = mock(RocketMQTemplate.class);
        SendResult result = mock(SendResult.class);
        when(result.getSendStatus()).thenReturn(SendStatus.FLUSH_DISK_TIMEOUT);
        when(broker.syncSend(eq(OrderCreatedEvent.TOPIC), any(OrderCreatedEvent.class)))
                .thenReturn(result);

        assertThrows(
                BusinessException.class,
                () ->
                        new OrderCreatedPublisher(provider(broker), mock(OrderAsyncWriter.class), "mq")
                                .publish(event));
    }

    @Test
    @DisplayName("inline 模式直接调用消费者，不依赖消息中间件")
    void publish_inlineModeCallsWriter() {
        OrderAsyncWriter writer = mock(OrderAsyncWriter.class);

        new OrderCreatedPublisher(provider(null), writer, "inline").publish(event);

        verify(writer).persist(event);
    }

    private static ObjectProvider<RocketMQTemplate> provider(RocketMQTemplate template) {
        return new ObjectProvider<>() {
            @Override
            public RocketMQTemplate getObject(Object... args) {
                return template;
            }

            @Override
            public RocketMQTemplate getIfAvailable() {
                return template;
            }

            @Override
            public RocketMQTemplate getIfUnique() {
                return template;
            }

            @Override
            public RocketMQTemplate getObject() {
                return template;
            }
        };
    }
}
