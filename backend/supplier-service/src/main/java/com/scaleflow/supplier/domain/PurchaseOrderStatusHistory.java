package com.scaleflow.supplier.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "purchase_order_status_history")
public class PurchaseOrderStatusHistory {

    @Id
    private UUID id;

    @Column(name = "purchase_order_id", nullable = false)
    private UUID purchaseOrderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 32)
    private PurchaseOrderStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 32)
    private PurchaseOrderStatus newStatus;

    @Column(length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PurchaseOrderStatusHistory() {
    }

    public PurchaseOrderStatusHistory(
            UUID purchaseOrderId,
            PurchaseOrderStatus previousStatus,
            PurchaseOrderStatus newStatus,
            String reason
    ) {
        this.id = UUID.randomUUID();
        this.purchaseOrderId = purchaseOrderId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.reason = reason;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getPurchaseOrderId() { return purchaseOrderId; }
    public PurchaseOrderStatus getPreviousStatus() { return previousStatus; }
    public PurchaseOrderStatus getNewStatus() { return newStatus; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
