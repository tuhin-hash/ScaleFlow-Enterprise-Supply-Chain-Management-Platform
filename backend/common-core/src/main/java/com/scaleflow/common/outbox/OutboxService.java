package com.scaleflow.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.common.events.DomainEvent;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Enqueues DomainEvent records into the service-local outbox_events table.
 * Propagation.MANDATORY ensures the outbox write always commits or rolls back atomically with the business change.
 */
public class OutboxService {

    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final int defaultMaxRetries;

    public OutboxService(
            OutboxEventRepository outboxRepository,
            ObjectMapper objectMapper,
            int defaultMaxRetries
    ) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.defaultMaxRetries = defaultMaxRetries;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public <T> OutboxEvent enqueue(String topic, DomainEvent<T> event) {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("Outbox topic must not be blank");
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize domain event " + event.eventType(), ex);
        }
        String aggregateId = event.aggregateId() != null && !event.aggregateId().isBlank()
                ? event.aggregateId()
                : event.eventId().toString();
        String aggregateType = event.aggregateType() != null && !event.aggregateType().isBlank()
                ? event.aggregateType()
                : "DOMAIN";
        String producer = event.producer() != null && !event.producer().isBlank()
                ? event.producer()
                : "scaleflow";

        OutboxEvent entity = new OutboxEvent(
                UUID.randomUUID(),
                event.eventId(),
                topic,
                event.eventType(),
                event.eventVersion() != null ? event.eventVersion() : DomainEvent.DEFAULT_VERSION,
                aggregateId,
                aggregateType,
                producer,
                event.correlationId(),
                event.causationId(),
                json,
                defaultMaxRetries
        );
        return outboxRepository.save(entity);
    }
}
