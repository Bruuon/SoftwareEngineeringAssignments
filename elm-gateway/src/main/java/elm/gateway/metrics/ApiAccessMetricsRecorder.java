package elm.gateway.metrics;

import elm.common.metrics.MetricSnapshot;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * 网关侧接口指标记录器：按时间桶累计每个接口的请求数、错误数与耗时。
 *
 * <p>只保留最近若干个桶，进程内存储，不做持久化—— 告警服务会周期性地把快照取走。
 */
@Component
public class ApiAccessMetricsRecorder {
    private final int bucketSeconds;
    private final int retentionSeconds;
    private final Clock clock;

    @Autowired
    public ApiAccessMetricsRecorder(
            @Value("${elm.metrics.bucket-seconds:10}") int bucketSeconds,
            @Value("${elm.metrics.retention-seconds:300}") int retentionSeconds) {
        this(bucketSeconds, retentionSeconds, Clock.systemUTC());
    }

    public ApiAccessMetricsRecorder(int bucketSeconds, int retentionSeconds, Clock clock) {
        this.bucketSeconds = bucketSeconds;
        this.retentionSeconds = retentionSeconds;
        this.clock = clock;
    }

    /** 记录一次已完成的接口调用。status 为响应码，costMillis 为耗时。 */
    public void record(String method, String path, int status, long costMillis) {
        throw new UnsupportedOperationException("待实现");
    }

    /** 导出当前保留的全部时间桶，按时间升序。 */
    public MetricSnapshot snapshot() {
        throw new UnsupportedOperationException("待实现");
    }

    /** 清空已采集的指标，供内部接口与测试使用。 */
    public void reset() {
        throw new UnsupportedOperationException("待实现");
    }
}
