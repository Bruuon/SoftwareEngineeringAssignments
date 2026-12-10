package elm.alert.notify;

import elm.alert.entity.AlertEvent;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 按事件上的 channels 逐个投递，只要有一个渠道成功就算已通知。 */
@Component
@RequiredArgsConstructor
public class NotificationDispatcher {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationDispatcher.class);

    private final NotificationChannelRegistry registry;

    /**
     * 单个渠道失败不影响其他渠道：告警宁可重复也不能因为一个 IM 挂了就丢。
     *
     * @return 是否至少有一个渠道投递成功
     */
    public boolean dispatch(AlertEvent event) {
        if (event == null || event.getChannels() == null || event.getChannels().isBlank()) {
            return false;
        }
        boolean delivered = false;
        for (String name : event.getChannels().split(",")) {
            Optional<AlertNotificationChannel> found = registry.find(name);
            if (found.isEmpty() || !found.get().configured()) {
                continue;
            }
            AlertNotificationChannel channel = found.get();
            try {
                channel.send(event);
                delivered = true;
            } catch (RuntimeException failure) {
                LOG.warn("渠道 {} 发送告警失败：{}", channel.name(), failure.getMessage());
            }
        }
        return delivered;
    }
}
