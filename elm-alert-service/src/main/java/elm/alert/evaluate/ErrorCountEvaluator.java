package elm.alert.evaluate;

import elm.common.metrics.EndpointMetric;

import org.springframework.stereotype.Component;

/** 错误数越线告警。 */
@Component
public class ErrorCountEvaluator extends AbstractAlertEvaluator {

    public ErrorCountEvaluator() {
        super("ERROR_COUNT", "错误数", "次");
    }

    @Override
    protected double measure(EndpointMetric endpoint) {
        return endpoint.errors();
    }
}
