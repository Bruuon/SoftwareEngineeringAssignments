package elm.trade.mq;

import elm.common.event.OrderCreatedEvent;
import elm.trade.service.impl.OrderAsyncWriter;

import lombok.extern.slf4j.Slf4j;

import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 订单创建事件投递。
 *
 * <p>生产环境走 RocketMQ：同步发送成功即视为下单成功，落库由消费者完成。
 * 测试环境可以把 {@code elm.order-async.mode} 设为 {@code inline}，直接调用消费者，
 * 既能复用同一套落库逻辑，也不需要在单元测试里启动 broker。
 */
@Slf4j
@Component
public class OrderCreatedPublisher {

    private final ObjectProvider<RocketMQTemplate> broker;
    private final OrderAsyncWriter inlineWriter;
    private final boolean inline;

    public OrderCreatedPublisher(
            ObjectProvider<RocketMQTemplate> broker,
            OrderAsyncWriter inlineWriter,
            @Value("${elm.order-async.mode:mq}") String mode) {
        this.broker = broker;
        this.inlineWriter = inlineWriter;
        this.inline = "inline".equalsIgnoreCase(mode);
    }

    public void publish(OrderCreatedEvent event) {
        if (inline) {
            inlineWriter.persist(event);
            return;
        }
        RocketMQTemplate template = broker.getIfAvailable();
        if (template == null) {
            throw new elm.common.exception.BusinessException("消息队列不可用，请稍后重试");
        }
        SendResult result = template.syncSend(OrderCreatedEvent.TOPIC, event);
        if (result == null || result.getSendStatus() != SendStatus.SEND_OK) {
            throw new elm.common.exception.BusinessException("下单消息投递失败，请稍后重试");
        }
    }
}
