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
    }
}
