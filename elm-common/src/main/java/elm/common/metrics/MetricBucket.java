package elm.common.metrics;

import java.util.List;

/**
 * 一个固定长度时间桶内的全部接口指标。
 *
 * <p>startEpochSecond 是桶的起始秒（按 bucketSeconds 对齐），告警服务据此裁剪评估窗口。
 */
public record MetricBucket(long startEpochSecond, List<EndpointMetric> endpoints) {}
