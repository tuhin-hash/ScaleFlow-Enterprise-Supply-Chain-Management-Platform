package com.scaleflow.gateway.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real Redis (Memurai 4.1.2 on localhost:6379) integration tests for Gateway distributed rate limiting
 * and distributed JWT revocation + outage fail-closed behavior.
 */
@Tag("redis")
class RedisGatewaySecurityIntegrationTest {

    private static final String SECRET = "gateway-redis-it-secret-key-at-least-32-bytes";

    private LettuceConnectionFactory createFactory(String host, int port) {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(host, port);
        LettuceClientConfiguration clientConfig = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(700))
                .build();
        LettuceConnectionFactory factory = new LettuceConnectionFactory(config, clientConfig);
        factory.afterPropertiesSet();
        return factory;
    }

    @Test
    void distributedRateLimitEnforces429AcrossTwoGatewayInstances() {
        LettuceConnectionFactory factoryA = createFactory("localhost", 6379);
        LettuceConnectionFactory factoryB = createFactory("localhost", 6379);
        ReactiveStringRedisTemplate templateA = new ReactiveStringRedisTemplate(factoryA);
        ReactiveStringRedisTemplate templateB = new ReactiveStringRedisTemplate(factoryB);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        String clientIp = "198.51.100." + (10 + (int) (Math.random() * 200));
        String key = "scaleflow:rl:login:" + clientIp;

        try {
            RedisRateLimitFilter instanceA = new RedisRateLimitFilter(templateA, mapper, 2, 30, 10, 30, 10, 30, 50, 30, false, true);
            RedisRateLimitFilter instanceB = new RedisRateLimitFilter(templateB, mapper, 2, 30, 10, 30, 10, 30, 50, 30, false, true);
            GatewayFilterChain okChain = ex -> Mono.empty();

            var ex1 = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login").header("X-Forwarded-For", clientIp).build());
            var ex2 = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login").header("X-Forwarded-For", clientIp).build());
            var ex3 = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login").header("X-Forwarded-For", clientIp).build());

            instanceA.filter(ex1, okChain).block();
            instanceB.filter(ex2, okChain).block();
            instanceA.filter(ex3, okChain).block();

            assertThat(ex1.getResponse().getStatusCode()).isNull();
            assertThat(ex2.getResponse().getStatusCode()).isNull();
            assertThat(ex3.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
            assertThat(ex3.getResponse().getHeaders().getFirst("Retry-After")).isNotBlank();
            assertThat(ex3.getResponse().getBodyAsString().block()).contains("RATE_LIMIT_EXCEEDED");
        } finally {
            templateA.delete(key).block();
            factoryA.destroy();
            factoryB.destroy();
        }
    }

    @Test
    void jwtValidationFilterRejectsRevokedJtiAndFailsClosedOnRedisOutage() {
        LettuceConnectionFactory factory = createFactory("localhost", 6379);
        ReactiveStringRedisTemplate redisTemplate = new ReactiveStringRedisTemplate(factory);
        LettuceConnectionFactory deadFactory = createFactory("localhost", 6399);
        ReactiveStringRedisTemplate deadTemplate = new ReactiveStringRedisTemplate(deadFactory);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        String jti = "gw-revoked-" + UUID.randomUUID();
        String jwt = Jwts.builder()
                .id(jti)
                .issuer("scaleflow-auth")
                .audience().add("scaleflow-api").and()
                .subject(UUID.randomUUID().toString())
                .claim("roles", "CUSTOMER")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        try {
            JwtValidationFilter filter = new JwtValidationFilter(SECRET, mapper, true, redisTemplate);
            GatewayFilterChain okChain = ex -> Mono.empty();

            // Valid before revocation
            var before = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/orders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt).build());
            filter.filter(before, okChain).block();
            assertThat(before.getResponse().getStatusCode()).isNull();

            // Revoke in Redis -> immediately 401
            redisTemplate.opsForValue().set("scaleflow:jwt:revoked:" + jti, "1", Duration.ofSeconds(60)).block();
            var after = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/orders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt).build());
            filter.filter(after, okChain).block();
            assertThat(after.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(after.getResponse().getBodyAsString().block()).contains("revoked");

            // Redis outage -> fails closed with 503
            JwtValidationFilter outageFilter = new JwtValidationFilter(SECRET, mapper, true, deadTemplate);
            var outage = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/orders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt).build());
            outageFilter.filter(outage, okChain).block();
            assertThat(outage.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        } finally {
            redisTemplate.delete("scaleflow:jwt:revoked:" + jti).block();
            factory.destroy();
            deadFactory.destroy();
        }
    }
}
