package com.scaleflow.supplier.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Centralized purchase order lifecycle state machine.
 */
public enum PurchaseOrderStatus {
    DRAFT,
    SUBMITTED,
    ACKNOWLEDGED,
    PARTIALLY_RECEIVED,
    RECEIVED,
    CANCELLED;

    private static final Map<PurchaseOrderStatus, Set<PurchaseOrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            DRAFT, EnumSet.of(SUBMITTED, CANCELLED),
            SUBMITTED, EnumSet.of(ACKNOWLEDGED, CANCELLED),
            ACKNOWLEDGED, EnumSet.of(PARTIALLY_RECEIVED, RECEIVED, CANCELLED),
            PARTIALLY_RECEIVED, EnumSet.of(PARTIALLY_RECEIVED, RECEIVED),
            RECEIVED, EnumSet.noneOf(PurchaseOrderStatus.class),
            CANCELLED, EnumSet.noneOf(PurchaseOrderStatus.class)
    );

    public boolean canTransitionTo(PurchaseOrderStatus next) {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(next);
    }
}
