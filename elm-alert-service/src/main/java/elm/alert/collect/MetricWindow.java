package elm.alert.collect;

import elm.common.metrics.EndpointMetric;
import elm.common.metrics.MetricBucket;
import elm.common.metrics.MetricSnapshot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 指标窗口聚合：把网关快照里落在评估窗口内的桶，按"方法 + 归一化路径"合并成接口级指标。
 *
 * <p>网关只负责记录，窗口多大由规则决定，所以裁剪逻辑放在告警服务这一侧。
 */
public final class MetricWindow {

    private MetricWindow() {}

    /**
     * @param snapshot 网关指标快照
     * @param windowSeconds 评估窗口长度（秒）
     * @param now 评估时刻，窗口为 [now - windowSeconds, now]
     */
    public static List<EndpointMetric> aggregate(
            MetricSnapshot snapshot, int windowSeconds, Instant now) {
        if (snapshot == null || snapshot.isEmpty()) {
            return List.of();
        }
        long earliest = now.getEpochSecond() - windowSeconds;
        Map<String, Merged> merged = new LinkedHashMap<>();
        for (MetricBucket bucket : snapshot.buckets()) {
            if (bucket.startEpochSecond() < earliest) {
                continue;
            }
            for (EndpointMetric metric : bucket.endpoints()) {
                merged.computeIfAbsent(
                                metric.method() + " " + metric.path(),
                                key -> new Merged(metric.method(), metric.path()))
                        .add(metric);
            }
        }
        List<EndpointMetric> result = new ArrayList<>(merged.size());
        for (Merged endpoint : merged.values()) {
            result.add(endpoint.toMetric());
        }
        result.sort(Comparator.comparing(EndpointMetric::path).thenComparing(EndpointMetric::method));
        return result;
    }

    /** 一个接口在窗口内的累加器。 */
    private static final class Merged {
        private final String method;
        private final String path;
        private long requests;
        private long errors;
        private long totalCostMs;
        private long maxCostMs;

        private Merged(String method, String path) {
            this.method = method;
            this.path = path;
        }

        private void add(EndpointMetric metric) {
            requests += metric.requests();
            errors += metric.errors();
            totalCostMs += metric.totalCostMs();
            maxCostMs = Math.max(maxCostMs, metric.maxCostMs());
        }

        private EndpointMetric toMetric() {
            return new EndpointMetric(method, path, requests, errors, totalCostMs, maxCostMs);
        }
    }
}
