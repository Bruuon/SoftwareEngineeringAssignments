package elm.account.mq;

import elm.account.mapper.RegistrationOutboxMapper;
import elm.common.event.UserRegisteredEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class RegistrationPublisher {

    private final RegistrationOutboxMapper outbox;
    private final RocketMQTemplate broker;

    @Scheduled(fixedDelayString = "${elm.registration.publish-delay-ms:1000}")
    public void publishPending() {
        for (Long userId : outbox.nextBatch()) {
            try {
                SendResult result =
                        broker.syncSend(UserRegisteredEvent.TOPIC, new UserRegisteredEvent(userId));
                if (result.getSendStatus() == SendStatus.SEND_OK) {
                    outbox.acknowledge(userId);
                } else {
                    log.warn("注册消息等待重发 userId={} status={}", userId, result.getSendStatus());
                }
            } catch (RuntimeException ex) {
                log.warn("注册消息等待重发 userId={}", userId, ex);
                return;
            }
        }
    }
}
