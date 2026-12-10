package elm.alert.evaluate;

import elm.common.metrics.EndpointMetric;

import org.springframework.stereotype.Component;

/** 平均响应时间越线告警。 */
@Component
public class AvgLatencyEvaluator extends AbstractAlertEvaluator {

    public AvgLatencyEvaluator() {
        super("AVG_LATENCY", "平均响应时间", "ms");
    }

    @Override
    protected double measure(EndpointMetric endpoint) {
        return endpoint.averageCostMs();
    }
}
