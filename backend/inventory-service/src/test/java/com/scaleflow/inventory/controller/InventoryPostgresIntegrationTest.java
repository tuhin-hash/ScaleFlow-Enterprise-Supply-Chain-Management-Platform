package com.scaleflow.inventory.controller;

import com.scaleflow.inventory.dto.InventoryDtos.*;
import com.scaleflow.inventory.repository.InventoryItemRepository;
import com.scaleflow.inventory.service.CategoryService;
import com.scaleflow.inventory.service.InventoryService;
import com.scaleflow.inventory.service.ProductService;
import com.scaleflow.inventory.service.WarehouseService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real PostgreSQL 14 integration test for inventory-service.
 * Runs only when POSTGRES_PASSWORD is set in the environment.
 */
@Tag("postgres")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest
class InventoryPostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private ProductService productService;
    @Autowired
    private WarehouseService warehouseService;
    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private InventoryItemRepository inventoryRepository;

    @Test
    void flywayMigrationsCreatedInventoryTablesOnPostgres() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );
        assertThat(tables).contains(
                "categories", "products", "warehouses",
                "inventory_items", "stock_reservations", "flyway_schema_history"
        );
    }

    @Test
    void optimisticLockReservationAndReleaseWorkOnRealPostgres() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        CategoryResponse cat = categoryService.create(new CreateCategoryRequest("PG-" + suffix, "PG Category", null));
        ProductResponse prod = productService.create(new CreateProductRequest("PG-SKU-" + suffix, "PG Product", null, cat.id(), new BigDecimal("25.00")));
        WarehouseResponse wh = warehouseService.create(new CreateWarehouseRequest("PG-WH-" + suffix, "PG Hub", "Mumbai"));

        try {
            inventoryService.adjustStock(new StockAdjustmentRequest(prod.id(), wh.id(), 10, 2));
            ReservationResponse res = inventoryService.reserveStock(new ReserveStockRequest(UUID.randomUUID(), prod.id(), wh.id(), 4, 15));

            var afterReserve = inventoryRepository.findByProductIdAndWarehouseId(prod.id(), wh.id()).orElseThrow();
            assertThat(afterReserve.getAvailableQty()).isEqualTo(6);
            assertThat(afterReserve.getReservedQty()).isEqualTo(4);
            assertThat(afterReserve.getVersion()).isGreaterThan(0L);

            inventoryService.releaseReservation(res.id());
            var afterRelease = inventoryRepository.findByProductIdAndWarehouseId(prod.id(), wh.id()).orElseThrow();
            assertThat(afterRelease.getAvailableQty()).isEqualTo(10);
            assertThat(afterRelease.getReservedQty()).isEqualTo(0);
        } finally {
            // Clean up test rows so scaleflow_inventory stays clean
            jdbcTemplate.update("DELETE FROM stock_reservations WHERE product_id = ?", prod.id());
            jdbcTemplate.update("DELETE FROM inventory_items WHERE product_id = ?", prod.id());
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", prod.id());
            jdbcTemplate.update("DELETE FROM warehouses WHERE id = ?", wh.id());
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", cat.id());
        }
    }
}
