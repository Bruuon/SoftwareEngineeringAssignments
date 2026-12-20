package elm.gateway;

import elm.common.auth.JwtTokens;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

@Configuration
public class GatewayConfiguration {
    @Bean
    RouteLocator serviceRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("agent", route -> route.path("/api/v1/agent/**").uri("lb://elm-agent-service"))
                .route(
                        "trade",
                        route ->
                                route.path(
                                                "/api/v1/merchant/shops/*/orders/**",
                                                "/api/v1/merchant/shops/*/analytics",
                                                "/api/v1/merchant/shops/*/analytics/**",
                                                "/api/v1/merchant/orders/**",
                                                "/api/v1/admin/refunds/**",
                                                "/api/v1/orders/**", "/api/v1/cart-items/**")
                                        .uri("lb://elm-trade-service"))
                .route(
                        "account",
                        route ->
                                route.path(
                                                "/api/v1/admin/merchants/**",
                                                "/api/v1/users/**",
                                                "/api/v1/auth/**",
                                                "/api/v1/merchants/**",
                                                "/api/v1/addresses/**")
                                        .uri("lb://elm-account-service"))
                .route(
                        "coupon",
                        route ->
                                route.path(
                                                "/api/v1/coupons/**",
                                                "/api/v1/coupon-templates/**",
                                                "/api/v1/coupon-recalls/**")
                                        .uri("lb://elm-coupon-service"))
                .route(
                        "shop",
                        route ->
                                route.path(
                                                "/api/v1/admin/shops/**",
                                                "/api/v1/admin/shop-audits/**",
                                                "/api/v1/merchant/shops/**",
                                                "/api/v1/merchant/products/**",
                                                "/api/v1/merchant/setmeals/**",
                                                "/api/v1/shops/**",
                                                "/api/v1/products/**",
                                                "/api/v1/setmeals/**",
                                                "/api/v1/files/**",
                                                "/uploads/**")
                                        .uri("lb://elm-shop-service"))
                .route("point", route -> route.path("/api/v1/points/transactions", "/api/v1/points/balance",
                                "/api/v1/points/mall/goods", "/api/v1/points/mall/redemptions", "/api/v1/points/sign-in",
                                "/api/v1/admin/point-rules/**")
                        .uri("lb://elm-point-service"))
                .route("wallet", route -> route.path(
                        "/api/v1/wallets/**", "/api/v1/admin/wallet-rules/**", "/api/v1/admin/wallets/**")
                        .uri("lb://elm-wallet-service"))
                .route("alert", route -> route.path("/api/v1/admin/api-alerts/**")
                        .uri("lb://elm-alert-service"))
                .build();
    }

    @Bean
    JwtTokens tokens(
            @Value("${elm.auth.secret}") String secret,
            @Value("${elm.auth.ttl:PT30M}") Duration ttl) {
        return new JwtTokens(secret, Clock.systemUTC(), ttl);
    }

    @Bean
    SlidingWindowRateLimiter gatewayRateLimiter(
            @Value("${elm.rate-limit.requests-per-second}") int requestsPerSecond) {
        return new SlidingWindowRateLimiter(requestsPerSecond, System::nanoTime);
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    CorsWebFilter corsFilter(@Value("${elm.cors.allowed-origins}") List<String> origins) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOriginPatterns(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("*"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return new CorsWebFilter(source);
    }
}
