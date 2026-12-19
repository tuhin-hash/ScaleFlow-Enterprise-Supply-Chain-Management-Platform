package com.scaleflow.common.outbox;

/**
 * Abstraction for dispatching serialized outbox events to the message broker (Apache Kafka).
 */
public interface OutboxPublisher {

    void publish(OutboxEvent event) throws Exception;
}
