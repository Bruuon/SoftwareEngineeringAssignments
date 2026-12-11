package elm.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import elm.common.LoginUser;
import elm.common.UserRole;
import elm.common.auth.JwtTokens;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.server.LocalServerPort;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "elm.auth.secret=0123456789abcdef0123456789abcdef",
            "elm.rate-limit.requests-per-second=3",
            "spring.cloud.nacos.discovery.enabled=false",
            "spring.cloud.discovery.enabled=false"
        })
@Import(GatewayRateLimitIntegrationTest.Upstream.class)
class GatewayRateLimitIntegrationTest {
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String ORDERS = "/api/v1/orders";
    private static final String IMAGE = "/uploads/images/demo.png";
    private static final String ORIGIN = "http://localhost:5173";

    private WebTestClient client;

    @Autowired
    private Upstream upstream;

    @Autowired
    private JwtTokens tokens;

    @LocalServerPort
    private int port;

    @BeforeEach
    void startWithFreshQuota() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        upstream.nanoTime.addAndGet(TimeUnit.SECONDS.toNanos(1));
        upstream.requests.set(0);
    }

    @Test
    void forwardsOnlyThreeOfTwentyConcurrentRequestsAndRecoversAfterOneSecond() {
        WebClient concurrentClient = WebClient.create("http://127.0.0.1:" + port);
        var statuses = Flux.range(0, 20)
                .flatMap(index -> concurrentClient.post().uri(LOGIN)
                        .exchangeToMono(response ->
                                response.releaseBody().thenReturn(response.statusCode())), 20)
                .collectList()
                .block(Duration.ofSeconds(15));

        assertThat(statuses).hasSize(20)
                .containsOnly(HttpStatus.OK, HttpStatus.TOO_MANY_REQUESTS)
                .filteredOn(HttpStatus.TOO_MANY_REQUESTS::equals)
                .hasSize(17);
        assertThat(upstream.requests.get()).isEqualTo(3);

        upstream.nanoTime.incrementAndGet();
        client.post().uri(LOGIN).exchange().expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        upstream.nanoTime.addAndGet(TimeUnit.SECONDS.toNanos(1) - 1);
        String token = tokens.issue(new LoginUser(42L, UserRole.CUSTOMER));
        client.get().uri(ORDERS).cookie(JwtTokens.COOKIE_NAME, token)
                .exchange().expectStatus().isOk();
        assertThat(upstream.requests.get()).isEqualTo(4);
    }

    @Test
    void sharesQuotaAcrossApiAndImagesAndKeepsCorsAndManagementAvailable() {
        client.get().uri(IMAGE).exchange().expectStatus().isOk();
        client.post().uri(LOGIN).exchange().expectStatus().isOk();
        client.get().uri(ORDERS).exchange().expectStatus().isUnauthorized();

        client.get().uri(ORDERS).header(HttpHeaders.ORIGIN, ORIGIN).exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN)
                .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectBody().json("{\"code\":0,\"msg\":\"系统繁忙\",\"data\":null}", true);
        client.get().uri(IMAGE).exchange().expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(upstream.requests.get()).isEqualTo(2);

        client.options().uri(ORDERS)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN);
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
        client.get().uri("/internal/api-metrics").exchange().expectStatus().isOk();
    }

    @Test
    void disablesTheFilterWhenConfiguredOff() {
        new ApplicationContextRunner()
                .withUserConfiguration(GatewayRateLimitFilter.class)
                .withPropertyValues("elm.rate-limit.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(GatewayRateLimitFilter.class));
    }

    @TestConfiguration
    static class Upstream {
        private final AtomicInteger requests = new AtomicInteger();
        private final AtomicLong nanoTime = new AtomicLong();

        @Bean(destroyMethod = "disposeNow")
        DisposableServer stubServer() {
            return HttpServer.create().host("127.0.0.1").port(0)
                    .handle((request, response) -> {
                        requests.incrementAndGet();
                        return response.sendString(Mono.just("ok"));
                    })
                    .bindNow();
        }

        @Bean
        RouteLocator stubRoutes(RouteLocatorBuilder builder, DisposableServer server) {
            return builder.routes()
                    .route("stub", route -> route.order(-1).path(LOGIN, IMAGE, ORDERS)
                            .uri("http://127.0.0.1:" + server.port()))
                    .build();
        }

        @Bean
        @Primary
        SlidingWindowRateLimiter testRateLimiter(
                @Value("${elm.rate-limit.requests-per-second}") int requestsPerSecond) {
            return new SlidingWindowRateLimiter(requestsPerSecond, nanoTime::get);
        }
    }
}
