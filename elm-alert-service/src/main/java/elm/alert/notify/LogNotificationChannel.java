package elm.alert.notify;

import elm.alert.entity.AlertEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 默认渠道：写日志，永远可用，方便本地和没有 IM 环境时仍能看到告警。 */
@Component
public class LogNotificationChannel implements AlertNotificationChannel {
    private static final Logger LOG = LoggerFactory.getLogger(LogNotificationChannel.class);

    @Override
    public String name() {
        return "LOG";
    }

    @Override
    public boolean configured() {
        return true;
    }

    @Override
    public void send(AlertEvent event) {
        LOG.warn("接口告警[{}] {}", event.getSeverity(), event.getMessage());
    }
}
