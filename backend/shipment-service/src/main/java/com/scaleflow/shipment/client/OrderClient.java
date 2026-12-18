package com.scaleflow.shipment.client;

import java.util.UUID;

public interface OrderClient {
    OrderSummary getOrder(UUID orderId, String bearerToken);

    record OrderSummary(UUID id, UUID userId, String status) {
    }
}
