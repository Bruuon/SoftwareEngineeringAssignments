package elm.common.metrics;

/**
 * 一个时间桶内，单个接口的访问指标。
 *
 * <p>method 与 path 一起构成接口身份；path 已把路径参数归一化成 {@code {id}}， 这样
 * /api/v1/orders/1 与 /api/v1/orders/2 会落进同一条指标，而不是把告警规则爆成上千条。
 *
 * <p>errors 只统计服务端错误（5xx）。4xx 属于调用方问题，不参与接口告警。
 */
public record EndpointMetric(
        String method, String path, long requests, long errors, long totalCostMs, long maxCostMs) {

    /** 平均响应时间（毫秒），没有请求时返回 0。 */
    public double averageCostMs() {
        return requests == 0 ? 0 : (double) totalCostMs / requests;
    }

    /** 错误率（百分比），没有请求时返回 0。 */
    public double errorRatePercent() {
        return requests == 0 ? 0 : errors * 100.0 / requests;
    }
}
