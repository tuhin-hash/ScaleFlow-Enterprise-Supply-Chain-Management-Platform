package com.scaleflow.notification.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Centralized notification lifecycle state machine.
 */
public enum NotificationStatus {
    PENDING,
    PROCESSING,
    SENT,
    FAILED,
    READ;

    private static final Map<NotificationStatus, Set<NotificationStatus>> ALLOWED_TRANSITIONS = Map.of(
            PENDING, EnumSet.of(PROCESSING, FAILED),
            PROCESSING, EnumSet.of(SENT, FAILED),
            SENT, EnumSet.of(READ),
            FAILED, EnumSet.of(PROCESSING),
            READ, EnumSet.noneOf(NotificationStatus.class)
    );

    public boolean canTransitionTo(NotificationStatus next) {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(next);
    }
}
