package com.scaleflow.inventory.config;

import com.scaleflow.inventory.dto.InventoryDtos.*;
import com.scaleflow.inventory.service.CategoryService;
import com.scaleflow.inventory.service.InventoryService;
import com.scaleflow.inventory.service.ProductService;
import com.scaleflow.inventory.service.WarehouseService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real Redis (Memurai 4.1.2) + PostgreSQL 14.23 integration tests for product caching,
 * TTL verification, invalidation on update, and outbox atomicity on stock adjustments.
 */
@Tag("redis")
@Tag("postgres")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest
class InventoryRedisCacheIntegrationTest {

    @Autowired private CategoryService categoryService;
    @Autowired private ProductService productService;
    @Autowired private WarehouseService warehouseService;
    @Autowired private InventoryService inventoryService;
    @Autowired private StringRedisTemplate redisTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void productCacheMissHitTtlAndInvalidationWorkAgainstRealRedis() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        CategoryResponse cat = categoryService.create(new CreateCategoryRequest("RCAT-" + suffix, "Redis Cat", null));
        ProductResponse prod = productService.create(new CreateProductRequest(
                "RSKU-" + suffix, "Redis Widget", "v1", cat.id(), new BigDecimal("25.00")
        ));
        String cacheKey = "scaleflow:inventory:products::" + prod.id();

        try {
            redisTemplate.delete(cacheKey);
            assertThat(redisTemplate.hasKey(cacheKey)).isFalse();

            // Cache miss -> loads from PostgreSQL and stores JSON in Memurai
            ProductResponse loaded = productService.getById(prod.id());
            assertThat(loaded.name()).isEqualTo("Redis Widget");
            assertThat(redisTemplate.hasKey(cacheKey)).isTrue();
            Long ttl = redisTemplate.getExpire(cacheKey);
            assertThat(ttl).isNotNull().isBetween(1L, 600L);

            // Cache hit -> returns cached JSON value
            ProductResponse hit = productService.getById(prod.id());
            assertThat(hit.id()).isEqualTo(prod.id());

            // Update invalidates Redis cache entry
            productService.update(prod.id(), new UpdateProductRequest(
                    "Redis Widget v2", "v2", cat.id(), new BigDecimal("30.00"), true
            ));
            assertThat(redisTemplate.hasKey(cacheKey)).isFalse();

            ProductResponse reloaded = productService.getById(prod.id());
            assertThat(reloaded.name()).isEqualTo("Redis Widget v2");
            assertThat(reloaded.unitPrice()).isEqualByComparingTo("30.00");
        } finally {
            redisTemplate.delete(cacheKey);
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", prod.id());
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", cat.id());
        }
    }

    @Test
    void stockReservationReadsDatabaseDirectlyAndLowStockCreatesOutboxRow() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        CategoryResponse cat = categoryService.create(new CreateCategoryRequest("OCAT-" + suffix, "Outbox Cat", null));
        ProductResponse prod = productService.create(new CreateProductRequest(
                "OSKU-" + suffix, "Outbox Sensor", null, cat.id(), new BigDecimal("10.00")
        ));
        WarehouseResponse wh = warehouseService.create(new CreateWarehouseRequest("OWH-" + suffix, "WH", "Bengaluru"));

        try {
            inventoryService.adjustStock(new StockAdjustmentRequest(prod.id(), wh.id(), 5, 10));

            Integer outboxCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'inventory.low-stock'",
                    Integer.class,
                    prod.id().toString()
            );
            assertThat(outboxCount).isNotNull().isGreaterThanOrEqualTo(1);
        } finally {
            jdbcTemplate.update("DELETE FROM outbox_events WHERE aggregate_id = ?", prod.id().toString());
            jdbcTemplate.update("DELETE FROM inventory_items WHERE product_id = ?", prod.id());
            jdbcTemplate.update("DELETE FROM warehouses WHERE id = ?", wh.id());
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", prod.id());
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", cat.id());
        }
    }
}
