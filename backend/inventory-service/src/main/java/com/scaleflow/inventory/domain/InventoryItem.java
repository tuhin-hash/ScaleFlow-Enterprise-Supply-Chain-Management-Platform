package com.scaleflow.inventory.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "inventory_items",
        uniqueConstraints = @UniqueConstraint(name = "uk_inventory_product_warehouse", columnNames = {"product_id", "warehouse_id"})
)
public class InventoryItem {

    @Id
    private UUID id;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "available_qty", nullable = false)
    private int availableQty;

    @Column(name = "reserved_qty", nullable = false)
    private int reservedQty;

    @Column(name = "reorder_threshold", nullable = false)
    private int reorderThreshold;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InventoryItem() {
    }

    public InventoryItem(UUID id, UUID productId, UUID warehouseId, int availableQty, int reorderThreshold) {
        this.id = id;
        this.productId = productId;
        this.warehouseId = warehouseId;
        this.availableQty = availableQty;
        this.reservedQty = 0;
        this.reorderThreshold = reorderThreshold;
        this.updatedAt = Instant.now();
    }

    public void adjustAvailable(int delta) {
        int next = this.availableQty + delta;
        if (next < 0) {
            throw new IllegalArgumentException("Adjustment would result in negative available stock");
        }
        this.availableQty = next;
        this.updatedAt = Instant.now();
    }

    public void updateReorderThreshold(int reorderThreshold) {
        this.reorderThreshold = reorderThreshold;
        this.updatedAt = Instant.now();
    }

    public void reserve(int quantity) {
        if (quantity <= 0 || this.availableQty < quantity) {
            throw new IllegalArgumentException("Insufficient available stock for reservation");
        }
        this.availableQty -= quantity;
        this.reservedQty += quantity;
        this.updatedAt = Instant.now();
    }

    public void release(int quantity) {
        if (quantity <= 0 || this.reservedQty < quantity) {
            throw new IllegalArgumentException("Cannot release more than reserved stock");
        }
        this.reservedQty -= quantity;
        this.availableQty += quantity;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public UUID getWarehouseId() { return warehouseId; }
    public int getAvailableQty() { return availableQty; }
    public int getReservedQty() { return reservedQty; }
    public int getReorderThreshold() { return reorderThreshold; }
    public Long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
