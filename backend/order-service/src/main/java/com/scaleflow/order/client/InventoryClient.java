package com.scaleflow.order.client;

import com.scaleflow.order.client.InventoryClientDtos.ProductSnapshot;
import com.scaleflow.order.client.InventoryClientDtos.ReservationResult;
import com.scaleflow.order.client.InventoryClientDtos.ReserveStockPayload;

import java.util.UUID;

/**
 * Abstraction for communicating with Product & Inventory Service over REST.
 */
public interface InventoryClient {

    ProductSnapshot getProduct(UUID productId, String bearerToken);

    ReservationResult reserveStock(ReserveStockPayload payload, String bearerToken);

    void releaseReservation(UUID reservationId, String bearerToken);
}
