package com.scaleflow.gateway.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.common.api.ApiResponse;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Component
public class JwtValidationFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtValidationFilter.class);
    private static final String REVOKED_JTI_PREFIX = "scaleflow:jwt:revoked:";
    private static final String EXPECTED_ISSUER = "scaleflow-auth";
    private static final String EXPECTED_AUDIENCE = "scaleflow-api";
    private static final java.util.regex.Pattern SAFE_ID = java.util.regex.Pattern.compile("^[a-zA-Z0-9._-]{1,64}$");

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/actuator/health",
            "/actuator/info"
    );

    private final SecretKey signingKey;
    private final ObjectMapper objectMapper;
    private final boolean redisRevocationEnabled;
    private final ReactiveStringRedisTemplate redisTemplate;

    /**
     * Backward-compatible constructor for unit tests without Redis.
     */
    public JwtValidationFilter(String secret, ObjectMapper objectMapper) {
        this(secret, objectMapper, false, null);
    }

    @Autowired
    public JwtValidationFilter(
            @Value("${scaleflow.jwt.secret}") String secret,
            ObjectMapper objectMapper,
            @Value("${scaleflow.redis.enabled:false}") boolean redisRevocationEnabled,
            @Nullable ReactiveStringRedisTemplate redisTemplate
    ) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.objectMapper = objectMapper;
        this.redisRevocationEnabled = redisRevocationEnabled;
        this.redisTemplate = redisTemplate;
        if (this.redisRevocationEnabled && this.redisTemplate == null) {
            throw new IllegalStateException("scaleflow.redis.enabled=true requires ReactiveStringRedisTemplate");
        }
    }

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        String rawCorr = request.getHeaders().getFirst("X-Correlation-Id");
        String correlationId = (rawCorr != null && SAFE_ID.matcher(rawCorr.trim()).matches())
                ? rawCorr.trim()
                : UUID.randomUUID().toString();
        String requestId = UUID.randomUUID().toString();

        final String finalCorrelationId = correlationId;
        var respHeaders = exchange.getResponse().getHeaders();
        respHeaders.set("X-Correlation-Id", finalCorrelationId);
        respHeaders.set("X-Request-Id", requestId);
        respHeaders.set("X-Content-Type-Options", "nosniff");
        respHeaders.set("X-Frame-Options", "DENY");
        respHeaders.set("Referrer-Policy", "no-referrer");
        respHeaders.set("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
        if (path.startsWith("/api/")) {
            respHeaders.set("Cache-Control", "no-store");
        }

        if (isPublicPath(path)) {
            ServerHttpRequest mutated = request.mutate()
                    .header("X-Correlation-Id", finalCorrelationId)
                    .header("X-Request-Id", requestId)
                    .build();
            return chain.filter(exchange.mutate().request(mutated).build());
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeUnauthorized(exchange, path, "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(7);
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(EXPECTED_ISSUER)
                    .requireAudience(EXPECTED_AUDIENCE)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String role = claims.get("roles", String.class);
            if (claims.getSubject() == null || claims.getSubject().isBlank() || role == null || role.isBlank()) {
                return writeUnauthorized(exchange, path, "Invalid JWT claims");
            }

            if ((path.startsWith("/actuator/metrics") || path.startsWith("/actuator/gateway"))
                    && !"ADMIN".equalsIgnoreCase(role)) {
                return writeError(exchange, HttpStatus.FORBIDDEN, "FORBIDDEN", "ADMIN role required for management endpoint", path);
            }

            if (redisRevocationEnabled && claims.getId() != null && !claims.getId().isBlank()) {
                return redisTemplate.hasKey(REVOKED_JTI_PREFIX + claims.getId())
                        .flatMap(revoked -> {
                            if (Boolean.TRUE.equals(revoked)) {
                                return writeError(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "JWT token has been revoked", path);
                            }
                            return forwardWithClaims(exchange, chain, request, claims, finalCorrelationId, requestId);
                        })
                        .onErrorResume(ex -> {
                            log.error("[JwtValidationFilter] Redis revocation check failed; failing closed with 503");
                            return writeError(exchange, HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "Token revocation store unavailable", path);
                        });
            }

            return forwardWithClaims(exchange, chain, request, claims, finalCorrelationId, requestId);
        } catch (JwtException | IllegalArgumentException ex) {
            return writeUnauthorized(exchange, path, "Invalid or expired JWT token");
        }
    }

    private Mono<Void> forwardWithClaims(
            ServerWebExchange exchange,
            GatewayFilterChain chain,
            ServerHttpRequest request,
            Claims claims,
            String correlationId,
            String requestId
    ) {
        ServerHttpRequest mutated = request.mutate()
                .headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Roles");
                    headers.set("X-User-Id", claims.getSubject());
                    headers.set("X-User-Roles", claims.get("roles", String.class));
                    headers.set("X-Correlation-Id", correlationId);
                    headers.set("X-Request-Id", requestId);
                })
                .build();
        return chain.filter(exchange.mutate().request(mutated).build());
    }

    private boolean isPublicPath(String path) {
        return PUBLIC_PATHS.stream().anyMatch(path::startsWith);
    }

    private Mono<Void> writeUnauthorized(ServerWebExchange exchange, String path, String message) {
        return writeError(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message, path);
    }

    private Mono<Void> writeError(
            ServerWebExchange exchange,
            HttpStatus status,
            String code,
            String message,
            String path
    ) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

        ApiResponse<Void> body = ApiResponse.error(code, message, null, path);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException e) {
            bytes = ("{\"success\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}}")
                    .getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
