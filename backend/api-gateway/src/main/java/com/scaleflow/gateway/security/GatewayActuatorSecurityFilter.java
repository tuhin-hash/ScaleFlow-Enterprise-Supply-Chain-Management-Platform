package com.scaleflow.gateway.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.common.api.ApiResponse;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Protects local API Gateway Actuator management endpoints (/actuator/metrics/**, /actuator/gateway/**).
 * Spring Cloud Gateway GlobalFilters do NOT run on local Actuator WebHandlers, so a WebFilter is required.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayActuatorSecurityFilter implements WebFilter {

    private static final String REVOKED_JTI_PREFIX = "scaleflow:jwt:revoked:";
    private static final String EXPECTED_ISSUER = "scaleflow-auth";
    private static final String EXPECTED_AUDIENCE = "scaleflow-api";

    private final SecretKey signingKey;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;
    private final ReactiveStringRedisTemplate redisTemplate;

    @Autowired
    public GatewayActuatorSecurityFilter(
            @Value("${scaleflow.jwt.secret}") String secret,
            ObjectMapper objectMapper,
            @Value("${scaleflow.redis.enabled:false}") boolean redisEnabled,
            @Nullable ReactiveStringRedisTemplate redisTemplate
    ) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.objectMapper = objectMapper;
        this.redisEnabled = redisEnabled;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!path.startsWith("/actuator/metrics") && !path.startsWith("/actuator/gateway")) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required", path);
        }

        String token = authHeader.substring(7);
        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(EXPECTED_ISSUER)
                    .requireAudience(EXPECTED_AUDIENCE)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException ex) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or expired JWT token", path);
        }

        String role = claims.get("roles", String.class);
        if (!"ADMIN".equalsIgnoreCase(role)) {
            return writeError(exchange, HttpStatus.FORBIDDEN, "FORBIDDEN", "ADMIN role required for management endpoint", path);
        }

        if (redisEnabled && redisTemplate != null && claims.getId() != null && !claims.getId().isBlank()) {
            return redisTemplate.hasKey(REVOKED_JTI_PREFIX + claims.getId())
                    .flatMap(revoked -> Boolean.TRUE.equals(revoked)
                            ? writeError(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "JWT token has been revoked", path)
                            : chain.filter(exchange))
                    .onErrorResume(ex -> writeError(exchange, HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "Token revocation store unavailable", path));
        }

        return chain.filter(exchange);
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String code, String message, String path) {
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
