package elm.alert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.alert.entity.AlertEvent;
import elm.alert.mapper.AlertEventMapper;
import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.exception.ParamException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

class AlertEventQueryTest {
    private final AlertEventMapper mapper = mock(AlertEventMapper.class);
    private final AlertEventQuery query = new AlertEventQuery(mapper);

    @Test
    void filtersBySeverityAndRuleAndKeepsPaging() {
        Page<AlertEvent> page = new Page<>(2, 20, 4);
        page.setRecords(List.of(event(1L, "CRITICAL")));
        when(mapper.selectPage(any(), any())).thenReturn(page);

        PageResult<AlertEvent> result = query.page(new PageQuery(2, 20), "critical", 3L);

        assertThat(result.getTotal()).isEqualTo(4L);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(20);
        assertThat(result.getRecords())
                .extracting(AlertEvent::getSeverity)
                .containsExactly("CRITICAL");

        ArgumentCaptor<Wrapper<AlertEvent>> captor = wrapperCaptor();
        verify(mapper).selectPage(any(), captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("severity").contains("rule_id");
    }

    @Test
    void omitsMissingFilters() {
        Page<AlertEvent> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(event(2L, "WARNING")));
        when(mapper.selectPage(any(), any())).thenReturn(page);

        PageResult<AlertEvent> result = query.page(new PageQuery(), null, null);

        assertThat(result.getRecords()).hasSize(1);
        ArgumentCaptor<Wrapper<AlertEvent>> captor = wrapperCaptor();
        verify(mapper).selectPage(any(), captor.capture());
        assertThat(captor.getValue().getSqlSegment()).doesNotContain("severity", "rule_id");
    }

    @Test
    void rejectsUnknownSeverity() {
        assertThatThrownBy(() -> query.page(new PageQuery(), "FATAL", null))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("不支持");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ArgumentCaptor<Wrapper<AlertEvent>> wrapperCaptor() {
        return (ArgumentCaptor) ArgumentCaptor.forClass(Wrapper.class);
    }

    private static AlertEvent event(long id, String severity) {
        AlertEvent event = new AlertEvent();
        event.setId(id);
        event.setSeverity(severity);
        return event;
    }
}
