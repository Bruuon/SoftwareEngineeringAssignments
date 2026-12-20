package elm.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;

import java.util.Optional;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
            "elm.auth.secret=0123456789abcdef0123456789abcdef",
            "spring.cloud.nacos.discovery.enabled=false",
            "spring.cloud.discovery.enabled=false"
        })
@AutoConfigureWebTestClient
class GatewayRoutesTest {
    private final RouteLocator routes;
    private final WebTestClient client;

    @Autowired
    GatewayRoutesTest(RouteLocator routes, WebTestClient client) {
        this.routes = routes;
        this.client = client.mutate().baseUrl("http://localhost").build();
    }

    @Test
    void mapsOldPathsToOwningServices() {
        assertRoute(
                "trade",
                "/merchant/shops/42/orders",
                "/merchant/shops/42/analytics",
                "/merchant/orders/4/dispatch",
                "/orders",
                "/orders/4/cancel",
                "/cart-items");
        assertRoute(
                "account",
                "/admin/merchants/4/review",
                "/auth/login",
                "/users/me",
                "/merchants",
                "/addresses/42/default");
        assertRoute("coupon", "/coupons/claims", "/coupon-templates/claimable", "/coupon-recalls");
        assertRoute(
                "shop",
                "/admin/shops/42/review",
                "/admin/shop-audits/42",
                "/merchant/shops/42/products",
                "/merchant/products/3",
                "/merchant/setmeals/2",
                "/shops/1/categories",
                "/shops/map",
                "/products/3",
                "/setmeals/2",
                "/files/images");
        assertEquals("shop", match("/uploads/images/1.png").orElseThrow().getId());
        assertTrue(match("/internal/shop/items/1/1").isEmpty());
    }

    @Test
    void exposesWalletPublicRoutesOnly() {
        assertRoute("wallet", "/wallets/me", "/admin/wallet-rules", "/admin/wallets/1/overdraft-limit");
        assertTrue(match("/internal/wallets/escrow-pay").isEmpty());
        assertTrue(match("/internal/wallets/after-sale-refund").isEmpty());
    }

    @Test
    void routesPointTransactionsToPointServiceOnly() {
        var route = match("/api/v1/points/transactions").orElse(null);
        assertTrue(route != null, "Missing route for point transactions");
        assertEquals("lb://elm-point-service", route.getUri().toString());
        assertTrue(match("/internal/points/deductions").isEmpty());
    }

    @Test
    void routesPointBalanceToPointService() {
        var route = match("/api/v1/points/balance").orElse(null);
        assertTrue(route != null, "Missing route for point balance");
        assertEquals("lb://elm-point-service", route.getUri().toString());
    }

    @Test
    void routesPointMallGoodsAndRedemptions() {
        for (String path : new String[] {"/api/v1/points/mall/goods", "/api/v1/points/mall/redemptions"}) {
            var route = match(path).orElse(null);
            assertTrue(route != null, "Missing points mall route: " + path);
            assertEquals("lb://elm-point-service", route.getUri().toString());
        }
    }

    @Test
    void routesAdminPointRulesToPointService() {
        for (String path : new String[] {"/api/v1/admin/point-rules", "/api/v1/admin/point-rules/8/status"}) {
            var route = match(path).orElse(null);
            assertTrue(route != null, "Missing points rule route: " + path);
            assertEquals("lb://elm-point-service", route.getUri().toString());
        }
    }

    @Test
    void routesRefundApisToTrade() {
        assertRoute("trade", "/orders/4/refund", "/orders/4/refund/appeal",
                "/merchant/orders/4/refund/review", "/admin/refunds", "/admin/refunds/4/review");
    }

    @Test
    void routesAdminAlertApisToAlertServiceOnly() {
        for (String suffix : new String[] {"/rules", "/rules/3", "/events", "/overview", "/evaluate"}) {
            var route = match("/api/v1/admin/api-alerts" + suffix).orElseThrow();
            assertEquals("alert", route.getId());
            assertEquals("lb://elm-alert-service", route.getUri().toString());
        }
        assertTrue(match("/internal/api-metrics").isEmpty());
    }

    @Test
    void routesPublicAgentRequestsToAgentServiceOnly() {
        for (String suffix : new String[] {"/status", "/sessions/s", "/sessions/s/messages"}) {
            var route = match("/api/v1/agent" + suffix).orElseThrow();
            assertEquals("lb://elm-agent-service", route.getUri().toString());
        }
        assertTrue(match("/internal/shop/agent/menu").isEmpty());
        assertTrue(match("/internal/coupon/agent/coupons").isEmpty());
        assertTrue(match("/internal/trade/agent/cart").isEmpty());
    }

    private void assertRoute(String expected, String... paths) {
        for (String path : paths) {
            assertEquals(expected, match("/api/v1" + path).orElseThrow().getId(), path);
        }
    }

    private Optional<Route> match(String path) {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path));
        return routes.getRoutes()
                .filterWhen(route -> Mono.from(route.getPredicate().apply(exchange)))
                .next()
                .blockOptional();
    }

    @Test
    void preflightAllowsCredentialsForConfiguredOrigins() {
        for (String origin : new String[] {"http://localhost:5173", "http://172.20.10.3:5173"}) {
            client.options()
                    .uri("/api/v1/orders")
                    .header(HttpHeaders.ORIGIN, origin)
                    .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                    .exchange()
                    .expectStatus()
                    .isOk()
                    .expectHeader()
                    .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin)
                    .expectHeader()
                    .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");
        }
    }

    @Test
    void preflightRejectsUnknownOrigin() {
        client.options()
                .uri("/api/v1/orders")
                .header(HttpHeaders.ORIGIN, "https://other.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange()
                .expectStatus()
                .isForbidden();
    }
}
