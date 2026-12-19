package com.scaleflow.inventory.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.scaleflow.inventory.dto.InventoryDtos.ProductInventorySummaryResponse;
import com.scaleflow.inventory.dto.InventoryDtos.ProductResponse;
import com.scaleflow.inventory.service.InventoryService;
import com.scaleflow.inventory.service.ProductService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.Map;

/**
 * Distributed Redis caching for read-heavy product catalog lookups (and short-TTL display inventory summaries).
 * NOTE: Stock reservations NEVER rely on cached inventory values; InventoryReservationTxHelper always reads PostgreSQL directly.
 * Uses typed Jackson2JsonRedisSerializer (no polymorphic default typing).
 */
@Configuration
@ConditionalOnProperty(name = "scaleflow.redis.enabled", havingValue = "true")
public class RedisCacheConfig {

    @Bean
    public CacheManager redisCacheManager(
            RedisConnectionFactory connectionFactory,
            @Value("${scaleflow.redis.products-ttl-seconds:600}") long productsTtlSeconds,
            @Value("${scaleflow.redis.inventory-summary-ttl-seconds:60}") long inventorySummaryTtlSeconds
    ) {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        RedisCacheConfiguration baseConfig = RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("scaleflow:inventory:")
                .disableCachingNullValues()
                .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()));

        RedisCacheConfiguration productsConfig = baseConfig
                .entryTtl(Duration.ofSeconds(productsTtlSeconds))
                .serializeValuesWith(SerializationPair.fromSerializer(
                        new Jackson2JsonRedisSerializer<>(mapper, ProductResponse.class)
                ));

        RedisCacheConfiguration summaryConfig = baseConfig
                .entryTtl(Duration.ofSeconds(inventorySummaryTtlSeconds))
                .serializeValuesWith(SerializationPair.fromSerializer(
                        new Jackson2JsonRedisSerializer<>(mapper, ProductInventorySummaryResponse.class)
                ));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(productsConfig)
                .withInitialCacheConfigurations(Map.of(
                        ProductService.PRODUCTS_CACHE, productsConfig,
                        InventoryService.INVENTORY_SUMMARY_CACHE, summaryConfig
                ))
                .build();
    }
}
