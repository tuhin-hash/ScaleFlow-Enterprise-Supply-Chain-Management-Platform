package com.scaleflow.supplier.controller;

import com.scaleflow.supplier.domain.AvailabilityStatus;
import com.scaleflow.supplier.dto.SupplierDtos.*;
import com.scaleflow.supplier.service.PurchaseOrderService;
import com.scaleflow.supplier.service.SupplierService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real PostgreSQL 14 integration test for supplier-service (scaleflow_suppliers).
 * Requires scaleflow_suppliers database to exist and SUPPLIER_POSTGRES_READY=true.
 */
@Tag("postgres")
@EnabledIfEnvironmentVariable(named = "SUPPLIER_POSTGRES_READY", matches = "true")
@SpringBootTest
class SupplierPostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SupplierService supplierService;
    @Autowired private PurchaseOrderService poService;

    @Test
    void flywayMigrationsCreatedSupplierTablesOnPostgres() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );
        assertThat(tables).contains(
                "suppliers", "supplier_products", "purchase_orders",
                "purchase_order_items", "purchase_order_status_history", "flyway_schema_history"
        );
    }

    @Test
    void supplierAndPurchaseOrderPersistenceWorkOnRealPostgres() {
        String code = "PG-SUP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        SupplierResponse sup = supplierService.register(new CreateSupplierRequest(
                code, "PG Logistics", "Alex", "alex@pglog.io", "+1-555-0199", "1 Way", "Dallas", "TX", "USA", "75001"
        ));
        try {
            SupplierProductResponse sp = supplierService.addProduct(sup.id(), new AddSupplierProductRequest(
                    UUID.randomUUID(), "PG-SKU-1", new BigDecimal("19.99"), 2, 3, AvailabilityStatus.AVAILABLE
            ));
            PurchaseOrderResponse po = poService.create(new CreatePurchaseOrderRequest(
                    sup.id(), LocalDate.now().plusDays(4), "USD", "PG test",
                    List.of(new PurchaseOrderItemInput(sp.id(), "PG Widget", 5))
            ));
            assertThat(po.totalAmount()).isEqualByComparingTo("99.95");
        } finally {
            jdbcTemplate.update("DELETE FROM purchase_orders WHERE supplier_id = ?", sup.id());
            jdbcTemplate.update("DELETE FROM suppliers WHERE id = ?", sup.id());
        }
    }
}
