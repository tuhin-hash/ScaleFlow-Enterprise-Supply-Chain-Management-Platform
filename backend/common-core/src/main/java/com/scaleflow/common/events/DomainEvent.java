package com.scaleflow.common.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Versioned standard domain event envelope shared across all ScaleFlow event-driven workflows.
 */
public record DomainEvent<T>(
        UUID eventId,
        String eventType,
        String eventVersion,
        String aggregateId,
        String aggregateType,
        String correlationId,
        String causationId,
        Instant occurredAt,
        String producer,
        T payload
) {
    public static final String DEFAULT_VERSION = "1.0";

    /**
     * Backward-compatible factory method preserved for Stage 1–6 callers and unit tests.
     */
    public static <T> DomainEvent<T> of(String eventType, String correlationId, T payload) {
        return new DomainEvent<>(
                UUID.randomUUID(),
                eventType,
                DEFAULT_VERSION,
                null,
                null,
                correlationId,
                null,
                Instant.now(),
                "unknown",
                payload
        );
    }

    /**
     * Full versioned event factory method for Stage 7 transactional outbox and Kafka publishing.
     */
    public static <T> DomainEvent<T> of(
            String eventType,
            String aggregateType,
            String aggregateId,
            String correlationId,
            String causationId,
            String producer,
            T payload
    ) {
        return new DomainEvent<>(
                UUID.randomUUID(),
                eventType,
                DEFAULT_VERSION,
                aggregateId,
                aggregateType,
                correlationId,
                causationId,
                Instant.now(),
                producer,
                payload
        );
    }
}
