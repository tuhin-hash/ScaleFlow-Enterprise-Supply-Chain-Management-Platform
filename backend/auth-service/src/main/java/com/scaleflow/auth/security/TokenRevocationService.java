package com.scaleflow.auth.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Tracks revoked access-token JTIs (never raw tokens).
 * Production mode uses distributed Redis (key "scaleflow:jwt:revoked:<jti>") with TTL matching token expiry
 * and fails closed (throws RevocationStoreUnavailableException -> HTTP 503) on Redis outages.
 * Local unit-test mode (scaleflow.redis.enabled=false) falls back to Spring CacheManager (Caffeine).
 */
@Service
public class TokenRevocationService {

    public static final String REVOKED_JTI_CACHE = "revokedJwtJtis";
    public static final String REDIS_KEY_PREFIX = "scaleflow:jwt:revoked:";

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);

    private final boolean redisEnabled;
    private final StringRedisTemplate redisTemplate;
    private final CacheManager cacheManager;
    private final long defaultTtlMs;

    /**
     * Backward-compatible constructor for isolated unit tests using Spring CacheManager.
     */
    public TokenRevocationService(CacheManager cacheManager) {
        this(false, null, cacheManager, 900_000L);
    }

    /**
     * Explicit constructor for Redis integration and multi-instance tests.
     */
    public TokenRevocationService(StringRedisTemplate redisTemplate, long defaultTtlMs) {
        this(true, redisTemplate, null, defaultTtlMs);
    }

    @Autowired
    public TokenRevocationService(
            @Value("${scaleflow.redis.enabled:false}") boolean redisEnabled,
            @Nullable StringRedisTemplate redisTemplate,
            @Nullable CacheManager cacheManager,
            @Value("${scaleflow.jwt.access-expiration-ms:900000}") long defaultTtlMs
    ) {
        this.redisEnabled = redisEnabled;
        this.redisTemplate = redisTemplate;
        this.cacheManager = cacheManager;
        this.defaultTtlMs = defaultTtlMs;
        if (this.redisEnabled && this.redisTemplate == null) {
            throw new IllegalStateException("scaleflow.redis.enabled=true requires StringRedisTemplate");
        }
    }

    public void revokeJti(String jti) {
        revokeJti(jti, Instant.now().plusMillis(defaultTtlMs));
    }

    public void revokeJti(String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank()) {
            return;
        }
        if (redisEnabled) {
            Duration ttl = computeTtl(expiresAt);
            try {
                redisTemplate.opsForValue().set(REDIS_KEY_PREFIX + jti, "1", ttl);
            } catch (DataAccessException ex) {
                log.error("[TokenRevocationService] Failed to persist revoked JTI in Redis");
                throw new RevocationStoreUnavailableException("Token revocation store is unavailable", ex);
            }
            return;
        }
        if (cacheManager != null) {
            Cache cache = cacheManager.getCache(REVOKED_JTI_CACHE);
            if (cache != null) {
                cache.put(jti, Boolean.TRUE);
            }
        }
    }

    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        if (redisEnabled) {
            try {
                return Boolean.TRUE.equals(redisTemplate.hasKey(REDIS_KEY_PREFIX + jti));
            } catch (DataAccessException ex) {
                log.error("[TokenRevocationService] Redis unreachable during revocation check; failing closed");
                throw new RevocationStoreUnavailableException("Token revocation store is unavailable", ex);
            }
        }
        if (cacheManager == null) {
            return false;
        }
        Cache cache = cacheManager.getCache(REVOKED_JTI_CACHE);
        return cache != null && Boolean.TRUE.equals(cache.get(jti, Boolean.class));
    }

    private Duration computeTtl(Instant expiresAt) {
        if (expiresAt == null) {
            return Duration.ofMillis(Math.max(1000L, defaultTtlMs));
        }
        long remainingMs = Duration.between(Instant.now(), expiresAt).toMillis();
        return Duration.ofMillis(Math.max(1000L, remainingMs));
    }
}
