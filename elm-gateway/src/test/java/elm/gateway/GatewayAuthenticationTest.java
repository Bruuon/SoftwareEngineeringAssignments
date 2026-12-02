package elm.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.auth.IdentityHeaders;
import elm.common.auth.JwtTokens;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpCookie;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

class GatewayAuthenticationTest {
    private static final String SECRET = "专用于测试的签名密钥和固定时间";
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private final ObjectMapper mapper = new ObjectMapper();
    private final JwtTokens tokens = tokensAt(NOW);

    private JwtTokens tokensAt(Instant time) {
        return new JwtTokens(SECRET, Clock.fixed(time, ZoneOffset.UTC), Duration.ofMinutes(30));
    }

    private String issue(JwtTokens issuer) {
        return issuer.issue(new LoginUser(42L, UserRole.CUSTOMER));
    }

    @Test
    void confirmedIdentityReplacesExternalHeaders() throws Exception {
        var request =
                MockServerHttpRequest.get("/api/v1/orders")
                        .header(IdentityHeaders.USER_ID, "51")
                        .header(IdentityHeaders.USER_ROLE, "ADMIN")
                        .header("TX_XID", "untrusted")
                        .cookie(new HttpCookie(JwtTokens.COOKIE_NAME, issue(tokens)))
                        .build();
        var captured = new AtomicReference<ServerWebExchange>();
        new GatewayAuthentication(tokens, mapper)
                .filter(
                        MockServerWebExchange.from(request),
                        next -> {
                            captured.set(next);
                            return Mono.empty();
                        })
                .block();
        var headers = captured.get().getRequest().getHeaders();
        assertEquals("42", headers.getFirst(IdentityHeaders.USER_ID));
        assertEquals("CUSTOMER", headers.getFirst(IdentityHeaders.USER_ROLE));
        assertNull(headers.getFirst("TX_XID"));
        assertNull(headers.getFirst("Cookie"));
    }

    @Test
    void rejectsExpiredMalformedAndUnsignedRequests() throws Exception {
        String expired = issue(tokensAt(NOW.minus(Duration.ofHours(1))));
        for (String value : new String[] {expired, "invalid", ""}) {
            var exchange =
                    MockServerWebExchange.from(
                            MockServerHttpRequest.get("/api/v1/orders")
                                    .cookie(new HttpCookie(JwtTokens.COOKIE_NAME, value)));
            new GatewayAuthentication(tokens, mapper)
                    .filter(
                            exchange,
                            next -> {
                                throw new AssertionError("未登录请求不能进入交易服务");
                            })
                    .block();
            assertEquals(401, exchange.getResponse().getRawStatusCode());
            assertEquals(
                    mapper.readTree(mapper.writeValueAsString(Result.error("未登录"))),
                    mapper.readTree(exchange.getResponse().getBodyAsString().block()));
        }
    }

    @Test
    void registrationAndImagesAllowAnonymousAccessAndStripIdentityHeaders() throws Exception {
        for (var builder :
                java.util.List.of(
                        MockServerHttpRequest.post("/api/v1/users/"),
                        MockServerHttpRequest.get("/uploads/images/demo.png"))) {
            var exchange = MockServerWebExchange.from(builder.header(IdentityHeaders.USER_ID, "5"));
            var captured = new AtomicReference<ServerWebExchange>();
            new GatewayAuthentication(tokens, mapper)
                    .filter(
                            exchange,
                            next -> {
                                captured.set(next);
                                return Mono.empty();
                            })
                    .block();
            assertNull(captured.get().getRequest().getHeaders().getFirst(IdentityHeaders.USER_ID));
        }
    }
}
