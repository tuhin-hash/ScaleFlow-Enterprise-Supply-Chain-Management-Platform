package com.scaleflow.gateway.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.common.api.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Atomic Redis-backed distributed rate limiting filter using a Lua INCR+PEXPIRE script.
 * Returns HTTP 429 Too Many Requests with Retry-After header when a route limit is exceeded.
 * Redis outage behavior is explicitly configurable via scaleflow.rate-limit.fail-open (defaults to false -> HTTP 503 on auth endpoints).
 */
@Component
@ConditionalOnProperty(name = "scaleflow.rate-limit.enabled", havingValue = "true")
public class RedisRateLimitFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitFilter.class);

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> RATE_LIMIT_SCRIPT = new DefaultRedisScript<>(
            """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            return {current, ttl}
            """,
            List.class
    );

    private final ReactiveStringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final long loginLimit;
    private final long loginWindowSeconds;
    private final long refreshLimit;
    private final long refreshWindowSeconds;
    private final long registerLimit;
    private final long registerWindowSeconds;
    private final long defaultLimit;
    private final long defaultWindowSeconds;
    private final boolean authFailOpen;
    private final boolean defaultFailOpen;

    public RedisRateLimitFilter(
            ReactiveStringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${scaleflow.rate-limit.login.limit:10}") long loginLimit,
            @Value("${scaleflow.rate-limit.login.window-seconds:60}") long loginWindowSeconds,
            @Value("${scaleflow.rate-limit.refresh.limit:20}") long refreshLimit,
            @Value("${scaleflow.rate-limit.refresh.window-seconds:60}") long refreshWindowSeconds,
            @Value("${scaleflow.rate-limit.register.limit:10}") long registerLimit,
            @Value("${scaleflow.rate-limit.register.window-seconds:60}") long registerWindowSeconds,
            @Value("${scaleflow.rate-limit.default.limit:120}") long defaultLimit,
            @Value("${scaleflow.rate-limit.default.window-seconds:60}") long defaultWindowSeconds,
            @Value("${scaleflow.rate-limit.auth-fail-open:false}") boolean authFailOpen,
            @Value("${scaleflow.rate-limit.default-fail-open:true}") boolean defaultFailOpen
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.loginLimit = loginLimit;
        this.loginWindowSeconds = loginWindowSeconds;
        this.refreshLimit = refreshLimit;
        this.refreshWindowSeconds = refreshWindowSeconds;
        this.registerLimit = registerLimit;
        this.registerWindowSeconds = registerWindowSeconds;
        this.defaultLimit = defaultLimit;
        this.defaultWindowSeconds = defaultWindowSeconds;
        this.authFailOpen = authFailOpen;
        this.defaultFailOpen = defaultFailOpen;
    }

    @Override
    public int getOrder() {
        return -200;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.startsWith("/actuator/")) {
            return chain.filter(exchange);
        }

        RoutePolicy policy = resolvePolicy(path);
        String clientKey = resolveClientKey(exchange);
        String redisKey = "scaleflow:rl:" + policy.bucket() + ":" + clientKey;
        long windowMs = policy.windowSeconds() * 1000L;

        return redisTemplate.execute(RATE_LIMIT_SCRIPT, List.of(redisKey), List.of(String.valueOf(windowMs)))
                .next()
                .flatMap(result -> {
                    long count = ((Number) result.get(0)).longValue();
                    long pttlMs = ((Number) result.get(1)).longValue();
                    long remaining = Math.max(0, policy.limit() - count);
                    exchange.getResponse().getHeaders().set("X-RateLimit-Limit", String.valueOf(policy.limit()));
                    exchange.getResponse().getHeaders().set("X-RateLimit-Remaining", String.valueOf(remaining));

                    if (count > policy.limit()) {
                        long retryAfterSeconds = Math.max(1, (pttlMs + 999) / 1000);
                        exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(retryAfterSeconds));
                        return writeError(
                                exchange,
                                HttpStatus.TOO_MANY_REQUESTS,
                                "RATE_LIMIT_EXCEEDED",
                                "Too many requests; retry after " + retryAfterSeconds + " seconds",
                                path
                        );
                    }
                    return chain.filter(exchange);
                })
                .onErrorResume(ex -> {
                    if (policy.failOpen()) {
                        log.warn("[RedisRateLimitFilter] Redis unavailable for bucket={} (fail-open); allowing request", policy.bucket());
                        return chain.filter(exchange);
                    }
                    log.error("[RedisRateLimitFilter] Redis unavailable for sensitive bucket={} (fail-closed); returning 503", policy.bucket());
                    return writeError(
                            exchange,
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "SERVICE_UNAVAILABLE",
                            "Rate limiting store unavailable",
                            path
                    );
                });
    }

    private RoutePolicy resolvePolicy(String path) {
        if (path.startsWith("/api/v1/auth/login")) {
            return new RoutePolicy("login", loginLimit, loginWindowSeconds, authFailOpen);
        }
        if (path.startsWith("/api/v1/auth/refresh")) {
            return new RoutePolicy("refresh", refreshLimit, refreshWindowSeconds, authFailOpen);
        }
        if (path.startsWith("/api/v1/auth/register")) {
            return new RoutePolicy("register", registerLimit, registerWindowSeconds, authFailOpen);
        }
        return new RoutePolicy("default", defaultLimit, defaultWindowSeconds, defaultFailOpen);
    }

    private String resolveClientKey(ServerWebExchange exchange) {
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        var remote = exchange.getRequest().getRemoteAddress();
        if (remote != null && remote.getAddress() != null) {
            return remote.getAddress().getHostAddress();
        }
        return "unknown";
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

    private record RoutePolicy(String bucket, long limit, long windowSeconds, boolean failOpen) {
    }
}
