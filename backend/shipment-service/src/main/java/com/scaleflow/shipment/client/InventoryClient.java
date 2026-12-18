package com.scaleflow.shipment.client;

import java.util.UUID;

public interface InventoryClient {
    void adjustStock(UUID productId, UUID warehouseId, int delta, String bearerToken);
}
