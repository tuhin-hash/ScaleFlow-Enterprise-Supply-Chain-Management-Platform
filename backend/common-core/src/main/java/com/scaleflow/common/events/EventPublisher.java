package com.scaleflow.common.events;

/**
 * Abstraction decoupling business services from the underlying event broker.
 * Stage 1 uses InMemoryEventPublisher; Stage 5+ introduces KafkaEventPublisher.
 */
public interface EventPublisher {

    <T> void publish(String topic, DomainEvent<T> event);
}
