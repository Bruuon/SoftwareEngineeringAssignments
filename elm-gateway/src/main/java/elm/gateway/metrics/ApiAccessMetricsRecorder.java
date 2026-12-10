package elm.gateway.metrics;

import elm.common.metrics.EndpointMetric;
import elm.common.metrics.MetricBucket;
import elm.common.metrics.MetricSnapshot;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 网关侧接口指标记录器：按时间桶累计每个接口的请求数、错误数与耗时。
 *
 * <p>只保留最近若干个桶，进程内存储，不做持久化—— 告警服务会周期性地把快照取走。
 * 内存占用由"桶数 × 接口数"决定，都做了上限：桶按 retentionSeconds 淘汰。
 */
@Component
public class ApiAccessMetricsRecorder {
    private final int bucketSeconds;
    private final int retentionSeconds;
    private final Clock clock;
    private final ConcurrentNavigableMap<Long, ConcurrentHashMap<EndpointKey, Counter>> buckets =
            new ConcurrentSkipListMap<>();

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
        long now = clock.instant().getEpochSecond();
        long bucketStart = now - Math.floorMod(now, bucketSeconds);
        EndpointKey key = new EndpointKey(method, ApiPathNormalizer.normalize(path));
        buckets.computeIfAbsent(bucketStart, start -> new ConcurrentHashMap<>())
                .computeIfAbsent(key, ignored -> new Counter())
                .add(status, costMillis);
        evictExpired(now);
    }

    /** 导出当前保留的全部时间桶，按时间升序。 */
    public MetricSnapshot snapshot() {
        long now = clock.instant().getEpochSecond();
        evictExpired(now);
        List<MetricBucket> snapshot =
                buckets.entrySet().stream()
                        .map(
                                bucket ->
                                        new MetricBucket(
                                                bucket.getKey(),
                                                bucket.getValue().entrySet().stream()
                                                        .map(
                                                                entry ->
                                                                        entry.getValue()
                                                                                .toMetric(
                                                                                        entry.getKey()))
                                                        .sorted(
                                                                Comparator.comparing(
                                                                                EndpointMetric::method)
                                                                        .thenComparing(EndpointMetric::path))
                                                        .toList()))
                        .toList();
        return new MetricSnapshot(now, bucketSeconds, snapshot);
    }

    /** 清空已采集的指标，供内部接口与测试使用。 */
    public void reset() {
        buckets.clear();
    }

    private void evictExpired(long now) {
        long oldestKept = now - retentionSeconds;
        buckets.headMap(oldestKept, true).clear();
    }

    private record EndpointKey(String method, String path) {}

    private static final class Counter {
        private final AtomicLong requests = new AtomicLong();
        private final AtomicLong errors = new AtomicLong();
        private final AtomicLong totalCostMs = new AtomicLong();
        private final AtomicLong maxCostMs = new AtomicLong();

        void add(int status, long costMillis) {
            requests.incrementAndGet();
            if (status >= 500) {
                errors.incrementAndGet();
            }
            totalCostMs.addAndGet(Math.max(costMillis, 0));
            maxCostMs.accumulateAndGet(Math.max(costMillis, 0), Math::max);
        }

        EndpointMetric toMetric(EndpointKey key) {
            return new EndpointMetric(
                    key.method(),
                    key.path(),
                    requests.get(),
                    errors.get(),
                    totalCostMs.get(),
                    maxCostMs.get());
        }
    }
}
