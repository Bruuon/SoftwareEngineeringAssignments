package elm.alert.evaluate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import elm.alert.entity.AlertRule;
import elm.common.exception.ParamException;
import elm.common.metrics.EndpointMetric;

import org.junit.jupiter.api.Test;

import java.util.List;

class AlertEvaluatorFactoryTest {
    private final AlertEvaluatorFactory factory =
            new AlertEvaluatorFactory(
                    List.of(
                            new ErrorRateEvaluator(),
                            new AvgLatencyEvaluator(),
                            new ErrorCountEvaluator(),
                            new RequestCountEvaluator()));

    @Test
    void resolvesEvaluatorByMetricNameIgnoringCase() {
        assertThat(factory.of("ERROR_RATE")).isInstanceOf(ErrorRateEvaluator.class);
        assertThat(factory.of("avg_latency")).isInstanceOf(AvgLatencyEvaluator.class);
        assertThat(factory.of("ERROR_COUNT")).isInstanceOf(ErrorCountEvaluator.class);
        assertThat(factory.of(" REQUEST_COUNT ")).isInstanceOf(RequestCountEvaluator.class);
    }

    @Test
    void rejectsUnknownBlankOrNullMetric() {
        assertThatThrownBy(() -> factory.of("SLOW_PAYMENT")).isInstanceOf(ParamException.class);
        assertThatThrownBy(() -> factory.of(" ")).isInstanceOf(ParamException.class);
        assertThatThrownBy(() -> factory.of(null)).isInstanceOf(ParamException.class);
    }

    @Test
    void acceptsNewMetricWithoutTouchingFactoryOrEngine() {
        AlertEvaluatorFactory extended =
                new AlertEvaluatorFactory(List.of(new ErrorRateEvaluator(), new PaymentFailureEvaluator()));

        assertThat(extended.of("payment_failure")).isInstanceOf(PaymentFailureEvaluator.class);
    }

    /** 测试专用的新指标：新增指标只需要多写这样一个类，工厂与引擎都不用改。 */
    static class PaymentFailureEvaluator implements AlertEvaluator {
        @Override
        public String metric() {
            return "PAYMENT_FAILURE";
        }

        @Override
        public String displayName() {
            return "支付失败数";
        }

        @Override
        public String unit() {
            return "次";
        }

        @Override
        public List<AlertFinding> evaluate(AlertRule rule, List<EndpointMetric> endpoints) {
            return List.of();
        }
    }
}
