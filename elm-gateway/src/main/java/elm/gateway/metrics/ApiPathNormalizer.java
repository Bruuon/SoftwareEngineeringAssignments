package elm.gateway.metrics;

/**
 * 把请求路径中的标识符归一化成占位符，避免每条订单都成为一条独立指标。
 *
 * <p>纯函数、无状态，放在这里而不是塞进过滤器，是为了能脱离 Web 环境单测。
 */
public final class ApiPathNormalizer {

    private ApiPathNormalizer() {}

    public static String normalize(String rawPath) {
        throw new UnsupportedOperationException("待实现");
    }
}
