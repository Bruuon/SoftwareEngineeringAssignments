package elm.alert.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import elm.alert.entity.AlertEvent;

import org.junit.jupiter.api.Test;

/** 默认渠道：永远可用，只写日志，不依赖任何外部配置。 */
class LogNotificationChannelTest {
    private final LogNotificationChannel channel = new LogNotificationChannel();

    @Test
    void isAlwaysAvailableAndNamedLog() {
        assertThat(channel.name()).isEqualTo("LOG");
        assertThat(channel.configured()).isTrue();
    }

    @Test
    void writesEventToLogWithoutThrowing() {
        AlertEvent event = new AlertEvent();
        event.setSeverity("CRITICAL");
        event.setMessage("GET /api/v1/orders 最近 60 秒错误率为 20.00%");

        assertThatCode(() -> channel.send(event)).doesNotThrowAnyException();
    }
}
