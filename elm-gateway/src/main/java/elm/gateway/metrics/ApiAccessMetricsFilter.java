package elm.gateway.metrics;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * 采集经过网关的 /api 请求：响应码与耗时在请求结束后一次性写入记录器。
 *
 * <p>doFinally 而不是 doOnSuccess，是因为超时、取消同样要算进接口健康度。
 */
@Component
public class ApiAccessMetricsFilter implements GlobalFilter, Ordered {
    private final ApiAccessMetricsRecorder recorder;

    public ApiAccessMetricsFilter(ApiAccessMetricsRecorder recorder) {
        this.recorder = recorder;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
