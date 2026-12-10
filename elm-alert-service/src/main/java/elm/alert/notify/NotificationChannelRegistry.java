package elm.alert.notify;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** 渠道注册表：按名字查实现，新增渠道只要多一个 Bean。 */
@Component
public class NotificationChannelRegistry {
    private final Map<String, AlertNotificationChannel> channels = new HashMap<>();

    public NotificationChannelRegistry(List<AlertNotificationChannel> channels) {
        for (AlertNotificationChannel channel : channels) {
            this.channels.put(channel.name(), channel);
        }
    }

    public Optional<AlertNotificationChannel> find(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(channels.get(name.trim().toUpperCase(Locale.ROOT)));
    }
}
