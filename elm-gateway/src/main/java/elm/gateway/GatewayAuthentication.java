package elm.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.auth.IdentityHeaders;
import elm.common.auth.JwtTokens;
import elm.common.auth.PublicEndpoints;

import org.springframework.http.HttpCookie;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

import java.util.Optional;

@Component
public class GatewayAuthentication implements WebFilter {
    private final JwtTokens tokens;
    private final byte[] unauthorizedBody;

    public GatewayAuthentication(JwtTokens tokens, ObjectMapper mapper)
            throws JsonProcessingException {
        this.tokens = tokens;
        this.unauthorizedBody = mapper.writeValueAsBytes(Result.error("未登录"));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();
        ServerHttpRequest.Builder downstream =
                request.mutate()
                        .headers(
                                headers -> {
                                    headers.remove(IdentityHeaders.USER_ID);
                                    headers.remove(IdentityHeaders.USER_ROLE);
                                    headers.remove("TX_XID");
                                });
        if (path.startsWith("/api/v1/")
                && !PublicEndpoints.allows(request.getMethodValue(), path)) {
            HttpCookie cookie = request.getCookies().getFirst(JwtTokens.COOKIE_NAME);
            Optional<LoginUser> identity =
                    cookie == null ? Optional.empty() : tokens.verify(cookie.getValue());
            if (identity.isEmpty()) {
                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
                return exchange.getResponse()
                        .writeWith(
                                Mono.just(
                                        exchange.getResponse()
                                                .bufferFactory()
                                                .wrap(unauthorizedBody)));
            }
            LoginUser user = identity.get();
            downstream.headers(
                    headers -> {
                        headers.set(IdentityHeaders.USER_ID, user.getId().toString());
                        headers.set(IdentityHeaders.USER_ROLE, user.getRole().name());
                    });
        }
        // 下游仅需要网关确认的身份，登录凭证留在网关。
        downstream.headers(headers -> headers.remove("Cookie"));
        return chain.filter(exchange.mutate().request(downstream.build()).build());
    }
}
