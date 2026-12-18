package com.scaleflow.supplier.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "purchase_order_items")
public class PurchaseOrderItem {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false)
    private PurchaseOrder purchaseOrder;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "supplier_product_id", nullable = false)
    private UUID supplierProductId;

    @Column(name = "product_name_snapshot", nullable = false, length = 200)
    private String productNameSnapshot;

    @Column(name = "supplier_sku_snapshot", nullable = false, length = 64)
    private String supplierSkuSnapshot;

    @Column(name = "unit_cost_snapshot", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitCostSnapshot;

    @Column(name = "quantity_ordered", nullable = false)
    private int quantityOrdered;

    @Column(name = "quantity_received", nullable = false)
    private int quantityReceived;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    protected PurchaseOrderItem() {
    }

    public PurchaseOrderItem(
            UUID id, UUID productId, UUID supplierProductId,
            String productNameSnapshot, String supplierSkuSnapshot,
            BigDecimal unitCostSnapshot, int quantityOrdered, BigDecimal lineTotal
    ) {
        this.id = id;
        this.productId = productId;
        this.supplierProductId = supplierProductId;
        this.productNameSnapshot = productNameSnapshot;
        this.supplierSkuSnapshot = supplierSkuSnapshot;
        this.unitCostSnapshot = unitCostSnapshot;
        this.quantityOrdered = quantityOrdered;
        this.quantityReceived = 0;
        this.lineTotal = lineTotal;
    }

    void attachTo(PurchaseOrder po) {
        this.purchaseOrder = po;
    }

    public void updateQuantityOrdered(int quantityOrdered) {
        this.quantityOrdered = quantityOrdered;
        this.lineTotal = this.unitCostSnapshot.multiply(BigDecimal.valueOf(quantityOrdered));
    }

    public void recordReceipt(int qty) {
        if (qty <= 0 || this.quantityReceived + qty > this.quantityOrdered) {
            throw new IllegalArgumentException("Receipt exceeds ordered quantity");
        }
        this.quantityReceived += qty;
    }

    public int getRemainingQuantity() {
        return this.quantityOrdered - this.quantityReceived;
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public UUID getSupplierProductId() { return supplierProductId; }
    public String getProductNameSnapshot() { return productNameSnapshot; }
    public String getSupplierSkuSnapshot() { return supplierSkuSnapshot; }
    public BigDecimal getUnitCostSnapshot() { return unitCostSnapshot; }
    public int getQuantityOrdered() { return quantityOrdered; }
    public int getQuantityReceived() { return quantityReceived; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
