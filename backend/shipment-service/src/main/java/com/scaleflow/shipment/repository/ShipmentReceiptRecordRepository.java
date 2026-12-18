package com.scaleflow.shipment.repository;

import com.scaleflow.shipment.domain.ShipmentReceiptRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ShipmentReceiptRecordRepository extends JpaRepository<ShipmentReceiptRecord, UUID> {
    Optional<ShipmentReceiptRecord> findByShipmentIdAndIdempotencyKey(UUID shipmentId, String idempotencyKey);
}
