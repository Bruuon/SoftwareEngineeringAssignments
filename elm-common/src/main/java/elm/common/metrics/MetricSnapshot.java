package elm.common.metrics;

import java.util.List;

/**
 * 网关对外暴露的一次指标快照，网关生产、告警服务消费。
 *
 * @param collectedAtEpochSecond 快照生成时间（秒）
 * @param bucketSeconds 单个时间桶的长度（秒）
 * @param buckets 按时间升序排列的时间桶
 */
public record MetricSnapshot(
        long collectedAtEpochSecond, int bucketSeconds, List<MetricBucket> buckets) {

    /** 尚未采集到任何流量时的空快照。 */
    public static MetricSnapshot empty() {
        return new MetricSnapshot(0, 0, List.of());
    }

    public boolean isEmpty() {
        return buckets == null || buckets.isEmpty();
    }
}
