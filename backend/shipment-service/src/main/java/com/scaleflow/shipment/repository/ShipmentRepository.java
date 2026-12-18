package com.scaleflow.shipment.repository;

import com.scaleflow.shipment.domain.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID>, JpaSpecificationExecutor<Shipment> {
    boolean existsByTrackingNumberIgnoreCase(String trackingNumber);
    Optional<Shipment> findByTrackingNumberIgnoreCase(String trackingNumber);
    List<Shipment> findAllByOrderId(UUID orderId);
    List<Shipment> findAllByPurchaseOrderId(UUID purchaseOrderId);
}
