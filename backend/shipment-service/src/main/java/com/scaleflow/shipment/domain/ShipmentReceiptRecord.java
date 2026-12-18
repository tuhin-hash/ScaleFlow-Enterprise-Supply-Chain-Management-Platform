package com.scaleflow.shipment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "shipment_receipt_records",
        uniqueConstraints = @UniqueConstraint(name = "uk_shipment_receipt_idem", columnNames = {"shipment_id", "idempotency_key"})
)
public class ShipmentReceiptRecord {

    @Id
    private UUID id;

    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    @Column(name = "purchase_order_id", nullable = false)
    private UUID purchaseOrderId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReceiptStatus status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "items_summary", nullable = false, length = 1000)
    private String itemsSummary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ShipmentReceiptRecord() {
    }

    public ShipmentReceiptRecord(UUID id, UUID shipmentId, UUID purchaseOrderId, UUID warehouseId, String idempotencyKey, String itemsSummary) {
        this.id = id;
        this.shipmentId = shipmentId;
        this.purchaseOrderId = purchaseOrderId;
        this.warehouseId = warehouseId;
        this.idempotencyKey = idempotencyKey;
        this.status = ReceiptStatus.PENDING_INVENTORY;
        this.itemsSummary = itemsSummary;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markCompleted() {
        this.status = ReceiptStatus.COMPLETED;
        this.failureReason = null;
        this.updatedAt = Instant.now();
    }

    public void markFailed(String reason) {
        this.status = ReceiptStatus.FAILED;
        this.failureReason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
        this.updatedAt = Instant.now();
    }

    public void resetForRetry() {
        this.status = ReceiptStatus.PENDING_INVENTORY;
        this.failureReason = null;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getShipmentId() { return shipmentId; }
    public UUID getPurchaseOrderId() { return purchaseOrderId; }
    public UUID getWarehouseId() { return warehouseId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public ReceiptStatus getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public String getItemsSummary() { return itemsSummary; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
