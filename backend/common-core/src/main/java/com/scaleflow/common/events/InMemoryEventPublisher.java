package com.scaleflow.common.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Local development adapter for EventPublisher.
 * Dispatches events in-process via Spring ApplicationEventPublisher and logs them.
 * NOTE: This is NOT Apache Kafka and does not provide durability or cross-process delivery.
 */
public class InMemoryEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(InMemoryEventPublisher.class);

    private final ApplicationEventPublisher springPublisher;

    public InMemoryEventPublisher(ApplicationEventPublisher springPublisher) {
        this.springPublisher = springPublisher;
    }

    @Override
    public <T> void publish(String topic, DomainEvent<T> event) {
        log.info("[InMemoryEventPublisher] topic={} eventType={} eventId={} correlationId={}",
                topic, event.eventType(), event.eventId(), event.correlationId());
        springPublisher.publishEvent(event);
    }
}
