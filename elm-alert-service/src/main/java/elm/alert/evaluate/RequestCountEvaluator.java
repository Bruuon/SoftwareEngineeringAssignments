package elm.alert.evaluate;

import elm.common.metrics.EndpointMetric;

import org.springframework.stereotype.Component;

/** 请求数越线告警（流量突增）。 */
@Component
public class RequestCountEvaluator extends AbstractAlertEvaluator {

    public RequestCountEvaluator() {
        super("REQUEST_COUNT", "请求数", "次");
    }

    @Override
    protected double measure(EndpointMetric endpoint) {
        return endpoint.requests();
    }
}
