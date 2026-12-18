package com.scaleflow.shipment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "shipments")
public class Shipment {

    @Id
    private UUID id;

    @Column(name = "shipment_number", nullable = false, unique = true, length = 64)
    private String shipmentNumber;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "purchase_order_id")
    private UUID purchaseOrderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "shipment_type", nullable = false, length = 32)
    private ShipmentType shipmentType;

    @Column(name = "origin_address", nullable = false, length = 300)
    private String originAddress;

    @Column(name = "destination_address", nullable = false, length = 300)
    private String destinationAddress;

    @Column(name = "carrier_name", nullable = false, length = 120)
    private String carrierName;

    @Column(name = "tracking_number", nullable = false, unique = true, length = 128)
    private String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ShipmentStatus status;

    @Column(name = "estimated_delivery_date")
    private LocalDate estimatedDeliveryDate;

    @Column(name = "actual_delivery_date")
    private LocalDate actualDeliveryDate;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Shipment() {
    }

    public Shipment(
            UUID id, String shipmentNumber, UUID orderId, UUID customerId, UUID purchaseOrderId,
            ShipmentType shipmentType, String originAddress, String destinationAddress,
            String carrierName, String trackingNumber, LocalDate estimatedDeliveryDate
    ) {
        this.id = id;
        this.shipmentNumber = shipmentNumber;
        this.orderId = orderId;
        this.customerId = customerId;
        this.purchaseOrderId = purchaseOrderId;
        this.shipmentType = shipmentType;
        this.originAddress = originAddress;
        this.destinationAddress = destinationAddress;
        this.carrierName = carrierName;
        this.trackingNumber = trackingNumber;
        this.status = ShipmentStatus.CREATED;
        this.estimatedDeliveryDate = estimatedDeliveryDate;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateCarrierTracking(String carrierName, String trackingNumber, LocalDate estimatedDeliveryDate) {
        this.carrierName = carrierName;
        this.trackingNumber = trackingNumber;
        if (estimatedDeliveryDate != null) {
            this.estimatedDeliveryDate = estimatedDeliveryDate;
        }
        this.updatedAt = Instant.now();
    }

    public void transitionTo(ShipmentStatus next) {
        if (!this.status.canTransitionTo(next)) {
            throw new IllegalStateException("Invalid shipment transition from " + this.status + " to " + next);
        }
        this.status = next;
        if (next == ShipmentStatus.DELIVERED) {
            this.actualDeliveryDate = LocalDate.now();
        }
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getShipmentNumber() { return shipmentNumber; }
    public UUID getOrderId() { return orderId; }
    public UUID getCustomerId() { return customerId; }
    public UUID getPurchaseOrderId() { return purchaseOrderId; }
    public ShipmentType getShipmentType() { return shipmentType; }
    public String getOriginAddress() { return originAddress; }
    public String getDestinationAddress() { return destinationAddress; }
    public String getCarrierName() { return carrierName; }
    public String getTrackingNumber() { return trackingNumber; }
    public ShipmentStatus getStatus() { return status; }
    public LocalDate getEstimatedDeliveryDate() { return estimatedDeliveryDate; }
    public LocalDate getActualDeliveryDate() { return actualDeliveryDate; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
