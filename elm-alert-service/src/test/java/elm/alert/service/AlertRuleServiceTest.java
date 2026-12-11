package elm.alert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertEvaluatorFactory;
import elm.alert.evaluate.AvgLatencyEvaluator;
import elm.alert.evaluate.ErrorCountEvaluator;
import elm.alert.evaluate.ErrorRateEvaluator;
import elm.alert.evaluate.RequestCountEvaluator;
import elm.alert.mapper.AlertRuleMapper;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import org.junit.jupiter.api.Test;

import java.util.List;

class AlertRuleServiceTest {
    private final AlertRuleMapper mapper = mock(AlertRuleMapper.class);
    private final AlertEvaluatorFactory evaluators =
            new AlertEvaluatorFactory(
                    List.of(
                            new ErrorRateEvaluator(),
                            new AvgLatencyEvaluator(),
                            new ErrorCountEvaluator(),
                            new RequestCountEvaluator()));
    private final AlertRuleService service = new AlertRuleService(mapper, evaluators);

    @Test
    void saveFillsDefaultsForOptionalFields() {
        AlertRule saved = service.save(null, draft());

        assertThat(saved.getEndpointPattern()).isEqualTo("/**");
        assertThat(saved.getSilenceSeconds()).isEqualTo(300);
        assertThat(saved.getSeverity()).isEqualTo("WARNING");
        assertThat(saved.getChannels()).isEqualTo("LOG");
        assertThat(saved.getEnabled()).isTrue();
        verify(mapper).insert(saved);
    }

    @Test
    void saveNormalizesVocabularyAndKeepsExplicitValues() {
        AlertRule draft = draft();
        draft.setMetric("error_rate");
        draft.setSeverity("critical");
        draft.setChannels("LOG,WEBHOOK");
        draft.setEndpointPattern("/api/v1/orders/**");

        AlertRule saved = service.save(null, draft);

        assertThat(saved.getMetric()).isEqualTo("ERROR_RATE");
        assertThat(saved.getSeverity()).isEqualTo("CRITICAL");
        assertThat(saved.getChannels()).isEqualTo("LOG,WEBHOOK");
        assertThat(saved.getEndpointPattern()).isEqualTo("/api/v1/orders/**");
    }

    @Test
    void saveRejectsMissingPayload() {
        assertThatThrownBy(() -> service.save(null, null))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("告警规则");
    }

    @Test
    void saveRejectsBlankName() {        AlertRule draft = draft();
        draft.setName("  ");

        assertThatThrownBy(() -> service.save(null, draft))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("规则名称");
    }

    @Test
    void saveRejectsUnsupportedMetric() {
        AlertRule draft = draft();
        draft.setMetric("FATAL_ERRORS");

        assertThatThrownBy(() -> service.save(null, draft))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("不支持");
    }

    @Test
    void saveRejectsNegativeThresholdButAllowsZero() {
        AlertRule negative = draft();
        negative.setThreshold(-1.0);
        assertThatThrownBy(() -> service.save(null, negative))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("阈值");

        AlertRule zero = draft();
        zero.setThreshold(0.0);
        assertThat(service.save(null, zero).getThreshold()).isZero();
    }

    @Test
    void saveRejectsWindowOutsideSupportedRange() {
        AlertRule tooShort = draft();
        tooShort.setWindowSeconds(5);
        assertThatThrownBy(() -> service.save(null, tooShort))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("窗口");

        AlertRule tooLong = draft();
        tooLong.setWindowSeconds(7200);
        assertThatThrownBy(() -> service.save(null, tooLong))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("窗口");
    }

    @Test
    void saveRejectsNegativeSilenceSeconds() {
        AlertRule draft = draft();
        draft.setSilenceSeconds(-1);

        assertThatThrownBy(() -> service.save(null, draft))
                .isInstanceOf(ParamException.class)
                .hasMessageContaining("静默");
    }

    @Test
    void saveUpdatesExistingRuleAndRejectsMissingOne() {
        AlertRule existing = draft();
        existing.setId(7L);
        when(mapper.selectById(7L)).thenReturn(existing);

        AlertRule saved = service.save(7L, draft());

        assertThat(saved.getId()).isEqualTo(7L);
        verify(mapper).updateById(saved);

        when(mapper.selectById(8L)).thenReturn(null);
        assertThatThrownBy(() -> service.save(8L, draft()))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("告警规则");
    }

    @Test
    void enabledRulesSkipDisabledOnesAndReturnStableOrder() {
        AlertRule third = rule(3L, true);
        AlertRule first = rule(1L, true);
        AlertRule disabled = rule(2L, false);
        when(mapper.selectList(null)).thenReturn(List.of(third, disabled, first));

        assertThat(service.list()).hasSize(3);
        assertThat(service.enabledRules())
                .extracting(AlertRule::getId)
                .containsExactly(1L, 3L);
    }

    @Test
    void statusAndRemoveRequireExistingRule() {
        AlertRule existing = rule(5L, true);
        when(mapper.selectById(5L)).thenReturn(existing);

        service.status(5L, false);
        assertThat(existing.getEnabled()).isFalse();
        verify(mapper).updateById(existing);

        service.remove(5L);
        verify(mapper).deleteById(5L);

        when(mapper.selectById(6L)).thenReturn(null);
        assertThatThrownBy(() -> service.status(6L, true))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.remove(6L)).isInstanceOf(NotFoundException.class);
    }

    private static AlertRule draft() {
        AlertRule rule = new AlertRule();
        rule.setName("下单接口错误率");
        rule.setMetric("ERROR_RATE");
        rule.setThreshold(5.0);
        rule.setWindowSeconds(60);
        return rule;
    }

    private static AlertRule rule(long id, boolean enabled) {
        AlertRule rule = draft();
        rule.setId(id);
        rule.setEnabled(enabled);
        return rule;
    }
}
