package com.scaleflow.shipment.controller;

import com.scaleflow.shipment.domain.Shipment;
import com.scaleflow.shipment.domain.ShipmentStatus;
import com.scaleflow.shipment.domain.ShipmentType;
import com.scaleflow.shipment.repository.ShipmentRepository;
import com.scaleflow.shipment.service.ShipmentTxHelper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real PostgreSQL 14 integration test for shipment-service (scaleflow_shipments).
 */
@Tag("postgres")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest
class ShipmentPostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ShipmentTxHelper txHelper;
    @Autowired private ShipmentRepository shipmentRepository;

    @Test
    void flywayMigrationsCreatedShipmentTablesOnPostgres() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );
        assertThat(tables).contains(
                "shipments", "shipment_tracking_events", "shipment_receipt_records", "flyway_schema_history"
        );
    }

    @Test
    void shipmentTrackingAndUniquenessWorkOnRealPostgres() {
        UUID shipId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String tracking = "PG-TRK-" + shipId.toString().substring(0, 8).toUpperCase();
        String shipNum = "SHP-PG-" + shipId.toString().substring(0, 6).toUpperCase();

        try {
            Shipment s = new Shipment(shipId, shipNum, orderId, UUID.randomUUID(), null,
                    ShipmentType.CUSTOMER_ORDER, "WH-1", "Cust Addr", "DHL", tracking, LocalDate.now().plusDays(2));
            txHelper.createShipment(s, "WH-1");
            txHelper.transitionStatus(shipId, ShipmentStatus.READY_FOR_PICKUP, "WH-1", "Staged");

            var loaded = shipmentRepository.findByTrackingNumberIgnoreCase(tracking).orElseThrow();
            assertThat(loaded.getStatus()).isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
            assertThat(txHelper.toResponse(loaded).trackingHistory()).hasSize(2);

            Shipment dup = new Shipment(UUID.randomUUID(), "SHP-DUP-" + shipId.toString().substring(0, 5), orderId, UUID.randomUUID(), null,
                    ShipmentType.CUSTOMER_ORDER, "WH-1", "Cust Addr", "DHL", tracking, LocalDate.now().plusDays(2));
            assertThatThrownBy(() -> txHelper.createShipment(dup, "WH-1"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbcTemplate.update("DELETE FROM shipments WHERE id = ?", shipId);
        }
    }
}
