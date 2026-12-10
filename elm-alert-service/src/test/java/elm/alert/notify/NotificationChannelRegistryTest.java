package elm.alert.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import java.util.List;

/** 渠道注册表：名字大小写、空格、空值与未注册都要能正确回答。 */
class NotificationChannelRegistryTest {
    private final AlertNotificationChannel log = mock(AlertNotificationChannel.class);
    private final NotificationChannelRegistry registry;

    NotificationChannelRegistryTest() {
        when(log.name()).thenReturn("LOG");
        registry = new NotificationChannelRegistry(List.of(log));
    }

    @Test
    void findsChannelIgnoringCaseAndSpaces() {
        assertThat(registry.find(" log ")).contains(log);
        assertThat(registry.find("LOG")).contains(log);
    }

    @Test
    void emptyOrUnknownNamesResolveToNothing() {
        assertThat(registry.find(null)).isEmpty();
        assertThat(registry.find("  ")).isEmpty();
        assertThat(registry.find("SMS")).isEmpty();
    }
}
