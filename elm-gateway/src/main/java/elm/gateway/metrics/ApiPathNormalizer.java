package elm.gateway.metrics;

import java.util.regex.Pattern;

/**
 * 把请求路径中的标识符归一化成占位符，避免每条订单都成为一条独立指标。
 *
 * <p>纯函数、无状态，放在这里而不是塞进过滤器，是为了能脱离 Web 环境单测。
 */
public final class ApiPathNormalizer {

    private static final Pattern NUMERIC = Pattern.compile("\\d+");

    private static final Pattern UUID =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    /** 极长的小写十六进制串，多半是订单号或追踪号，不当作固定路径段。 */
    private static final Pattern LONG_HEX = Pattern.compile("[0-9a-f]{16,}");

    private static final String PLACEHOLDER = "{id}";

    private ApiPathNormalizer() {}

    public static String normalize(String rawPath) {
        if (rawPath == null || rawPath.isEmpty()) {
            return "";
        }
        String path = rawPath;
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if ("/".equals(path)) {
            return path;
        }
        String[] segments = path.split("/");
        StringBuilder normalized = new StringBuilder(path.length());
        for (String segment : segments) {
            if (segment.isEmpty()) {
                continue;
            }
            normalized.append('/').append(isIdentifier(segment) ? PLACEHOLDER : segment);
        }
        return normalized.length() == 0 ? "/" : normalized.toString();
    }

    private static boolean isIdentifier(String segment) {
        return NUMERIC.matcher(segment).matches()
                || UUID.matcher(segment).matches()
                || LONG_HEX.matcher(segment).matches();
    }
}
