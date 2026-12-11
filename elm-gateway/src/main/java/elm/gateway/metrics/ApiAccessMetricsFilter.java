package elm.gateway.metrics;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * 采集经过网关的 /api 请求：响应码与耗时在请求结束后一次性写入记录器。
 *
 * <p>doFinally 而不是 doOnSuccess，是因为超时、取消同样要算进接口健康度。
 * 未被赋值的响应码（连接中断、超时）按 5xx 统计，否则故障流量会凭空消失。
 */
@Component
public class ApiAccessMetricsFilter implements GlobalFilter, Ordered {

    /** 只统计平台业务接口，静态资源与内部接口不计入告警口径。 */
    private static final String API_PREFIX = "/api/";

    private final ApiAccessMetricsRecorder recorder;

    public ApiAccessMetricsFilter(ApiAccessMetricsRecorder recorder) {
        this.recorder = recorder;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String method = request.getMethodValue();
        String path = request.getURI().getPath();
        if (path == null || !path.startsWith(API_PREFIX)) {
            return chain.filter(exchange);
        }
        long startNanos = System.nanoTime();
        return chain.filter(exchange)
                .doFinally(
                        signal -> {
                            HttpStatus status = exchange.getResponse().getStatusCode();
                            long costMillis =
                                    Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
                            recorder.record(
                                    method, path, status == null ? 503 : status.value(), costMillis);
                        });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
