package com.scaleflow.shipment.client;

import java.util.List;
import java.util.UUID;

public interface SupplierClient {
    PurchaseOrderSummary getPurchaseOrder(UUID purchaseOrderId, String bearerToken);
    void receiveItems(UUID purchaseOrderId, List<ReceiveLine> items, String notes, String bearerToken);

    record PurchaseOrderSummary(UUID id, String status, List<PurchaseOrderLine> items) {
    }

    record PurchaseOrderLine(UUID id, UUID productId, int quantityOrdered, int quantityReceived) {
    }

    record ReceiveLine(UUID purchaseOrderItemId, int quantityReceived) {
    }
}
