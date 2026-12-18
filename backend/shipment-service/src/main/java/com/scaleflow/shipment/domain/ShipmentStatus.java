package com.scaleflow.shipment.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Centralized shipment lifecycle state machine.
 */
public enum ShipmentStatus {
    CREATED,
    READY_FOR_PICKUP,
    PICKED_UP,
    IN_TRANSIT,
    OUT_FOR_DELIVERY,
    DELIVERED,
    FAILED_DELIVERY,
    RETURNED,
    CANCELLED;

    private static final Map<ShipmentStatus, Set<ShipmentStatus>> ALLOWED_TRANSITIONS = Map.of(
            CREATED, EnumSet.of(READY_FOR_PICKUP, CANCELLED),
            READY_FOR_PICKUP, EnumSet.of(PICKED_UP, CANCELLED),
            PICKED_UP, EnumSet.of(IN_TRANSIT, FAILED_DELIVERY),
            IN_TRANSIT, EnumSet.of(OUT_FOR_DELIVERY, DELIVERED, FAILED_DELIVERY, RETURNED),
            OUT_FOR_DELIVERY, EnumSet.of(DELIVERED, FAILED_DELIVERY, RETURNED),
            FAILED_DELIVERY, EnumSet.of(OUT_FOR_DELIVERY, RETURNED, CANCELLED),
            DELIVERED, EnumSet.of(RETURNED),
            RETURNED, EnumSet.noneOf(ShipmentStatus.class),
            CANCELLED, EnumSet.noneOf(ShipmentStatus.class)
    );

    public boolean canTransitionTo(ShipmentStatus next) {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(next);
    }
}
