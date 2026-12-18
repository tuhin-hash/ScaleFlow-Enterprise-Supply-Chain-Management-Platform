package com.scaleflow.shipment.repository;

import com.scaleflow.shipment.domain.ShipmentTrackingEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShipmentTrackingEventRepository extends JpaRepository<ShipmentTrackingEvent, UUID> {
    List<ShipmentTrackingEvent> findAllByShipmentIdOrderByEventTimestampAsc(UUID shipmentId);
}
