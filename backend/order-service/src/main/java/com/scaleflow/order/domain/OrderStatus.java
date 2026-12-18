package com.scaleflow.order.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Centralized order lifecycle state machine.
 */
public enum OrderStatus {
    PENDING,
    PAYMENT_PENDING,
    CONFIRMED,
    CANCELLED,
    FAILED;

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            PENDING, EnumSet.of(PAYMENT_PENDING, CONFIRMED, CANCELLED, FAILED),
            PAYMENT_PENDING, EnumSet.of(CONFIRMED, CANCELLED, FAILED),
            CONFIRMED, EnumSet.of(CANCELLED),
            CANCELLED, EnumSet.noneOf(OrderStatus.class),
            FAILED, EnumSet.noneOf(OrderStatus.class)
    );

    public boolean canTransitionTo(OrderStatus next) {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(next);
    }
}
