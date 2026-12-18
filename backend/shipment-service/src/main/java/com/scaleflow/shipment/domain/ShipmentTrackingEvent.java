package com.scaleflow.shipment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipment_tracking_events")
public class ShipmentTrackingEvent {

    @Id
    private UUID id;

    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 32)
    private ShipmentStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 32)
    private ShipmentStatus newStatus;

    @Column(length = 200)
    private String location;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "event_timestamp", nullable = false, updatable = false)
    private Instant eventTimestamp;

    protected ShipmentTrackingEvent() {
    }

    public ShipmentTrackingEvent(UUID shipmentId, ShipmentStatus previousStatus, ShipmentStatus newStatus, String location, String description) {
        this.id = UUID.randomUUID();
        this.shipmentId = shipmentId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.location = location;
        this.description = description;
        this.eventTimestamp = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getShipmentId() { return shipmentId; }
    public ShipmentStatus getPreviousStatus() { return previousStatus; }
    public ShipmentStatus getNewStatus() { return newStatus; }
    public String getLocation() { return location; }
    public String getDescription() { return description; }
    public Instant getEventTimestamp() { return eventTimestamp; }
}
