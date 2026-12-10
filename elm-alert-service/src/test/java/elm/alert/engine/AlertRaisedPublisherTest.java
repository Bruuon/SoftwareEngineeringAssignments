package elm.alert.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.alert.entity.AlertEvent;
import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertFinding;
import elm.alert.mapper.AlertEventMapper;
import elm.alert.service.AlertEventService;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class AlertRaisedPublisherTest {
    private final AlertCooldownTracker cooldown = mock(AlertCooldownTracker.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final AlertEventService events =
            new AlertEventService(mock(AlertEventMapper.class));
    private final AlertRaisedPublisher subject =
            new AlertRaisedPublisher(cooldown, publisher, events);

    @Test
    void publishesAlertEventWhenCooldownAllows() {
        when(cooldown.allow(7L, "GET /api/v1/orders/{id}", 300)).thenReturn(true);

        assertThat(subject.publish(finding())).isTrue();

        ArgumentCaptor<AlertEvent> captor = ArgumentCaptor.forClass(AlertEvent.class);
        verify(publisher).publishEvent(captor.capture());
        AlertEvent event = captor.getValue();
        assertThat(event.getRuleId()).isEqualTo(7L);
        assertThat(event.getRuleName()).isEqualTo("下单接口错误率");
        assertThat(event.getEndpoint()).isEqualTo("GET /api/v1/orders/{id}");
        assertThat(event.getStatus()).isEqualTo("OPEN");
        assertThat(event.getChannels()).isEqualTo("LOG");
    }

    @Test
    void staysQuietWhileStillCoolingDown() {
        when(cooldown.allow(anyLong(), anyString(), anyInt())).thenReturn(false);

        assertThat(subject.publish(finding())).isFalse();
        verify(publisher, never()).publishEvent(any());
    }

    private static AlertFinding finding() {
        AlertRule rule = new AlertRule();
        rule.setId(7L);
        rule.setName("下单接口错误率");
        rule.setMetric("ERROR_RATE");
        rule.setThreshold(5.0);
        rule.setWindowSeconds(60);
        rule.setSilenceSeconds(300);
        rule.setSeverity("CRITICAL");
        rule.setChannels("LOG");
        return new AlertFinding(
                rule,
                "GET /api/v1/orders/{id}",
                12.5,
                "GET /api/v1/orders/{id} 最近 60 秒错误率为 12.50%，达到告警阈值 5.00%");
    }
}
