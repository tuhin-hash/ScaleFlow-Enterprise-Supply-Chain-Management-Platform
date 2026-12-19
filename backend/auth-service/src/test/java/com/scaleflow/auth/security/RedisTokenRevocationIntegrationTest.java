package com.scaleflow.auth.security;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real Redis (Memurai 4.1.2 on localhost:6379) integration tests for distributed JWT JTI revocation.
 */
@Tag("redis")
class RedisTokenRevocationIntegrationTest {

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
    void revokedJtiPropagatesAcrossTwoIndependentInstancesAndExpires() throws InterruptedException {
        LettuceConnectionFactory factoryA = createFactory("localhost", 6379);
        LettuceConnectionFactory factoryB = createFactory("localhost", 6379);
        StringRedisTemplate templateA = new StringRedisTemplate(factoryA);
        StringRedisTemplate templateB = new StringRedisTemplate(factoryB);
        String jti = "test-jti-" + UUID.randomUUID();

        try {
            TokenRevocationService instanceA = new TokenRevocationService(templateA, 900_000L);
            TokenRevocationService instanceB = new TokenRevocationService(templateB, 900_000L);

            assertThat(instanceB.isRevoked(jti)).isFalse();

            // Revoke on Instance A with 2-second TTL
            instanceA.revokeJti(jti, Instant.now().plusSeconds(2));

            // Immediately rejected on independent Instance B
            assertThat(instanceB.isRevoked(jti)).isTrue();
            assertThat(templateB.hasKey(TokenRevocationService.REDIS_KEY_PREFIX + jti)).isTrue();
            Long ttlSeconds = templateB.getExpire(TokenRevocationService.REDIS_KEY_PREFIX + jti);
            assertThat(ttlSeconds).isNotNull().isBetween(1L, 3L);

            // Expires automatically
            Thread.sleep(2300L);
            assertThat(instanceB.isRevoked(jti)).isFalse();
        } finally {
            templateA.delete(TokenRevocationService.REDIS_KEY_PREFIX + jti);
            factoryA.destroy();
            factoryB.destroy();
        }
    }

    @Test
    void redisOutageFailsClosedWithRevocationStoreUnavailableException() {
        LettuceConnectionFactory deadFactory = createFactory("localhost", 6399);
        StringRedisTemplate deadTemplate = new StringRedisTemplate(deadFactory);
        TokenRevocationService service = new TokenRevocationService(deadTemplate, 900_000L);

        try {
            assertThatThrownBy(() -> service.isRevoked("jti-outage-check"))
                    .isInstanceOf(RevocationStoreUnavailableException.class);
        } finally {
            deadFactory.destroy();
        }
    }
}
