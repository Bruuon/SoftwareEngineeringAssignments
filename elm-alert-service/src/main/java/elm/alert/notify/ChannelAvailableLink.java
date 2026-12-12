package elm.alert.notify;

import elm.alert.entity.AlertEvent;

import lombok.RequiredArgsConstructor;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 渠道可用性：事件指定的渠道全都没配置时，没有推送的必要。 */
@Component
@Order(20)
@RequiredArgsConstructor
public class ChannelAvailableLink extends AbstractSuppressionLink {
    private final NotificationChannelRegistry registry;

    @Override
    protected boolean blocked(AlertEvent event) {
        if (event.getChannels() == null || event.getChannels().isBlank()) {
            return true;
        }
        for (String name : event.getChannels().split(",")) {
            Optional<AlertNotificationChannel> found = registry.find(name);
            if (found.isPresent() && found.get().configured()) {
                return false;
            }
        }
        return true;
    }
}
