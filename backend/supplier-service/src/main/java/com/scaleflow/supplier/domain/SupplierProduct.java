package com.scaleflow.supplier.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "supplier_products",
        uniqueConstraints = @UniqueConstraint(name = "uk_supplier_product", columnNames = {"supplier_id", "product_id"})
)
public class SupplierProduct {

    @Id
    private UUID id;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "supplier_sku", nullable = false, length = 64)
    private String supplierSku;

    @Column(name = "unit_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitCost;

    @Column(name = "minimum_order_quantity", nullable = false)
    private int minimumOrderQuantity;

    @Column(name = "lead_time_days", nullable = false)
    private int leadTimeDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "availability_status", nullable = false, length = 32)
    private AvailabilityStatus availabilityStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SupplierProduct() {
    }

    public SupplierProduct(
            UUID id, UUID supplierId, UUID productId, String supplierSku,
            BigDecimal unitCost, int minimumOrderQuantity, int leadTimeDays,
            AvailabilityStatus availabilityStatus
    ) {
        this.id = id;
        this.supplierId = supplierId;
        this.productId = productId;
        this.supplierSku = supplierSku;
        this.unitCost = unitCost;
        this.minimumOrderQuantity = minimumOrderQuantity;
        this.leadTimeDays = leadTimeDays;
        this.availabilityStatus = availabilityStatus;
        this.createdAt = Instant.now();
    }

    public void updateTerms(BigDecimal unitCost, int minimumOrderQuantity, int leadTimeDays, AvailabilityStatus status) {
        this.unitCost = unitCost;
        this.minimumOrderQuantity = minimumOrderQuantity;
        this.leadTimeDays = leadTimeDays;
        this.availabilityStatus = status;
    }

    public UUID getId() { return id; }
    public UUID getSupplierId() { return supplierId; }
    public UUID getProductId() { return productId; }
    public String getSupplierSku() { return supplierSku; }
    public BigDecimal getUnitCost() { return unitCost; }
    public int getMinimumOrderQuantity() { return minimumOrderQuantity; }
    public int getLeadTimeDays() { return leadTimeDays; }
    public AvailabilityStatus getAvailabilityStatus() { return availabilityStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
