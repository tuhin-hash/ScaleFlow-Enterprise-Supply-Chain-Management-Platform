package com.scaleflow.gateway.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class JwtValidationFilterTest {

    private static final String SECRET = "gateway-unit-test-secret-key-at-least-32-bytes";
    private JwtValidationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtValidationFilter(SECRET, new ObjectMapper().findAndRegisterModules());
    }

    @Test
    void publicPath_passesThroughWithoutToken() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login").build());
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().getRequest().getHeaders().getFirst("X-Correlation-Id")).isNotBlank();
    }

    @Test
    void protectedPath_missingTokenReturns401Json() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/auth/me").build());
        GatewayFilterChain chain = ex -> Mono.error(new AssertionError("Should not reach downstream"));

        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"success\":false").contains("UNAUTHORIZED");
    }

    @Test
    void protectedPath_validTokenStripsSpoofedHeadersAndInjectsVerifiedClaims() {
        String jwt = Jwts.builder()
                .issuer("scaleflow-auth")
                .audience().add("scaleflow-api").and()
                .subject("user-123")
                .claim("roles", "ADMIN")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        var request = MockServerHttpRequest.get("/api/v1/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .header("X-User-Id", "spoofed-id")
                .header("X-User-Roles", "SUPER_ROOT")
                .header("X-Correlation-Id", "bad\r\ninjected")
                .build();
        var exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo("user-123");
        assertThat(captured.get().getRequest().getHeaders().getFirst("X-User-Roles")).isEqualTo("ADMIN");
        assertThat(captured.get().getRequest().getHeaders().getFirst("X-Correlation-Id")).doesNotContain("\r").doesNotContain("\n");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-Frame-Options")).isEqualTo("DENY");
    }

    @Test
    void protectedPath_wrongIssuerAndCustomerOnActuatorMetricsRejected() {
        String wrongIssuer = Jwts.builder()
                .issuer("evil-issuer")
                .audience().add("scaleflow-api").and()
                .subject("user-123")
                .claim("roles", "ADMIN")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        var exWrong = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/orders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + wrongIssuer).build());
        filter.filter(exWrong, ex -> Mono.error(new AssertionError("Should reject wrong issuer"))).block();
        assertThat(exWrong.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        String customerJwt = Jwts.builder()
                .issuer("scaleflow-auth")
                .audience().add("scaleflow-api").and()
                .subject("cust-1")
                .claim("roles", "CUSTOMER")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        var exMetrics = MockServerWebExchange.from(MockServerHttpRequest.get("/actuator/metrics")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerJwt).build());
        filter.filter(exMetrics, ex -> Mono.error(new AssertionError("Should reject CUSTOMER on metrics"))).block();
        assertThat(exMetrics.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
