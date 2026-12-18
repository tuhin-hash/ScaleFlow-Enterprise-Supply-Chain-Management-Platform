package com.scaleflow.auth.security;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

/**
 * Tracks revoked access-token JTIs using Spring Cache (Caffeine in Stage 1, Redis in Stage 6).
 */
@Service
public class TokenRevocationService {

    public static final String REVOKED_JTI_CACHE = "revokedJwtJtis";

    private final CacheManager cacheManager;

    public TokenRevocationService(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public void revokeJti(String jti) {
        if (jti == null || jti.isBlank()) {
            return;
        }
        Cache cache = cacheManager.getCache(REVOKED_JTI_CACHE);
        if (cache != null) {
            cache.put(jti, Boolean.TRUE);
        }
    }

    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        Cache cache = cacheManager.getCache(REVOKED_JTI_CACHE);
        return cache != null && Boolean.TRUE.equals(cache.get(jti, Boolean.class));
    }
}
