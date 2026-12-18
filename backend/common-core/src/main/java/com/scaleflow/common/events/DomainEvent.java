package com.scaleflow.common.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Standard domain event envelope shared across all event-driven workflows.
 */
public record DomainEvent<T>(
        UUID eventId,
        String eventType,
        Instant occurredAt,
        String correlationId,
        T payload
) {
    public static <T> DomainEvent<T> of(String eventType, String correlationId, T payload) {
        return new DomainEvent<>(UUID.randomUUID(), eventType, Instant.now(), correlationId, payload);
    }
}
