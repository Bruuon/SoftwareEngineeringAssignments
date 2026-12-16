package elm.trade.mq;

import elm.common.event.OrderCreatedEvent;
import elm.trade.service.impl.OrderAsyncWriter;

import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 订单创建事件投递。
 *
 * <p>生产环境走 RocketMQ：同步发送成功即视为下单成功，落库由消费者完成。
 * 测试环境可以把 {@code elm.order-async.mode} 设为 {@code inline}，直接调用消费者。
 */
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
        throw new UnsupportedOperationException();
    }
}
