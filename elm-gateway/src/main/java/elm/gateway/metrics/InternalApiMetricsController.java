package elm.gateway.metrics;

import elm.common.metrics.MetricSnapshot;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 网关内部的指标快照接口，只给告警服务拉取，不对外暴露。
 *
 * <p>路径故意放在 /internal 下：网关只为 /api/v1 建路由，所以这里不会转发到下游服务。
 */
@RestController
@RequestMapping("/internal/api-metrics")
public class InternalApiMetricsController {
    private final ApiAccessMetricsRecorder recorder;

    public InternalApiMetricsController(ApiAccessMetricsRecorder recorder) {
        this.recorder = recorder;
    }

    @GetMapping
    public MetricSnapshot snapshot() {
        throw new UnsupportedOperationException("待实现");
    }

    @DeleteMapping
    public void reset() {
        throw new UnsupportedOperationException("待实现");
    }
}
