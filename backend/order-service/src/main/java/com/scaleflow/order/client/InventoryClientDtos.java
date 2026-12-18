package com.scaleflow.order.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class InventoryClientDtos {

    private InventoryClientDtos() {
    }

    public record ProductSnapshot(
            UUID id,
            String sku,
            String name,
            BigDecimal unitPrice,
            boolean active
    ) {
    }

    public record ReserveStockPayload(
            UUID orderId,
            UUID productId,
            UUID warehouseId,
            int quantity,
            Integer ttlMinutes
    ) {
    }

    public record ReservationResult(
            UUID id,
            UUID orderId,
            UUID productId,
            UUID warehouseId,
            int quantity,
            String status,
            Instant expiresAt
    ) {
    }
}
