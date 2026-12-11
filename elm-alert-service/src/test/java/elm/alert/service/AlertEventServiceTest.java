package elm.alert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.alert.entity.AlertEvent;
import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertFinding;
import elm.alert.mapper.AlertEventMapper;
import elm.common.exception.NotFoundException;

import org.junit.jupiter.api.Test;

import java.util.List;

class AlertEventServiceTest {
    private final AlertEventMapper mapper = mock(AlertEventMapper.class);
    private final AlertEventService service = new AlertEventService(mapper);

    @Test
    void recordSnapshotsRuleAndFindingIntoEvent() {
        AlertEvent event = service.record(finding(rule()));

        assertThat(event.getRuleId()).isEqualTo(7L);
        assertThat(event.getRuleName()).isEqualTo("下单接口错误率");
        assertThat(event.getMetric()).isEqualTo("ERROR_RATE");
        assertThat(event.getEndpoint()).isEqualTo("GET /api/v1/orders/{id}");
        assertThat(event.getObservedValue()).isEqualTo(12.5);
        assertThat(event.getThreshold()).isEqualTo(5.0);
        assertThat(event.getMessage()).contains("错误率");
        assertThat(event.getStatus()).isEqualTo("OPEN");
        assertThat(event.getNotified()).isFalse();
        assertThat(event.getChannels()).isEqualTo("LOG");
        verify(mapper).insert(event);
    }

    @Test
    void recordFallsBackToDefaultSeverityAndChannel() {
        AlertRule rule = rule();
        rule.setSeverity(null);
        rule.setChannels("  ");

        AlertEvent event = service.record(finding(rule));

        assertThat(event.getSeverity()).isEqualTo("WARNING");
        assertThat(event.getChannels()).isEqualTo("LOG");
    }

    @Test
    void ackMarksEventAcknowledged() {
        AlertEvent stored = stored(3L, "OPEN");
        when(mapper.selectById(3L)).thenReturn(stored);

        service.ack(3L);

        assertThat(stored.getStatus()).isEqualTo("ACKED");
        verify(mapper).updateById(stored);
    }

    @Test
    void ackRejectsMissingEvent() {
        when(mapper.selectById(4L)).thenReturn(null);

        assertThatThrownBy(() -> service.ack(4L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("告警事件");
    }

    @Test
    void markNotifiedFlipsFlag() {
        AlertEvent stored = stored(5L, "OPEN");
        when(mapper.selectById(5L)).thenReturn(stored);

        service.markNotified(5L);

        assertThat(stored.getNotified()).isTrue();
        verify(mapper).updateById(stored);
    }

    @Test
    void overviewCountsOpenAndAcknowledgedEvents() {
        when(mapper.selectCount(isNull())).thenReturn(6);
        when(mapper.selectCount(notNull())).thenReturn(2);
        when(mapper.selectList(any())).thenReturn(List.of(stored(9L, "OPEN")));

        AlertEventService.AlertOverview overview = service.overview();

        assertThat(overview.total()).isEqualTo(6L);
        assertThat(overview.open()).isEqualTo(2L);
        assertThat(overview.acknowledged()).isEqualTo(4L);
        assertThat(overview.latest()).extracting(AlertEvent::getId).containsExactly(9L);
    }

    private static AlertFinding finding(AlertRule rule) {
        return new AlertFinding(
                rule,
                "GET /api/v1/orders/{id}",
                12.5,
                "GET /api/v1/orders/{id} 最近 60 秒错误率为 12.50%，达到告警阈值 5.00%");
    }

    private static AlertRule rule() {
        AlertRule rule = new AlertRule();
        rule.setId(7L);
        rule.setName("下单接口错误率");
        rule.setMetric("ERROR_RATE");
        rule.setThreshold(5.0);
        rule.setWindowSeconds(60);
        rule.setSeverity("CRITICAL");
        rule.setChannels("LOG");
        return rule;
    }

    private static AlertEvent stored(long id, String status) {
        AlertEvent event = new AlertEvent();
        event.setId(id);
        event.setStatus(status);
        event.setNotified(false);
        return event;
    }
}
