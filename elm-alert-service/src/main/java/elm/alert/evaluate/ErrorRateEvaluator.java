package elm.alert.evaluate;

import elm.common.metrics.EndpointMetric;

import org.springframework.stereotype.Component;

/** 服务端错误率（5xx 占比）越线告警。 */
@Component
public class ErrorRateEvaluator extends AbstractAlertEvaluator {

    public ErrorRateEvaluator() {
        super("ERROR_RATE", "错误率", "%");
    }

    @Override
    protected double measure(EndpointMetric endpoint) {
        return endpoint.errorRatePercent();
    }
}
