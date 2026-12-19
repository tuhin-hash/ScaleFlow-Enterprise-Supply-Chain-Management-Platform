package com.scaleflow.common.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.kafka.core.KafkaTemplate;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Dispatches outbox records to Apache Kafka with bounded acknowledgment timeout and tracing headers.
 */
public class KafkaOutboxPublisher implements OutboxPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final long sendTimeoutMs;

    public KafkaOutboxPublisher(KafkaTemplate<String, String> kafkaTemplate, long sendTimeoutMs) {
        this.kafkaTemplate = kafkaTemplate;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    @Override
    public void publish(OutboxEvent event) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(
                event.getTopic(),
                event.getAggregateId(),
                event.getPayload()
        );
        record.headers().add(new RecordHeader("eventId", event.getEventId().toString().getBytes(StandardCharsets.UTF_8)));
        record.headers().add(new RecordHeader("eventType", event.getEventType().getBytes(StandardCharsets.UTF_8)));
        record.headers().add(new RecordHeader("eventVersion", event.getEventVersion().getBytes(StandardCharsets.UTF_8)));
        record.headers().add(new RecordHeader("producer", event.getProducer().getBytes(StandardCharsets.UTF_8)));
        if (event.getCorrelationId() != null && !event.getCorrelationId().isBlank()) {
            record.headers().add(new RecordHeader("correlationId", event.getCorrelationId().getBytes(StandardCharsets.UTF_8)));
        }
        if (event.getCausationId() != null && !event.getCausationId().isBlank()) {
            record.headers().add(new RecordHeader("causationId", event.getCausationId().getBytes(StandardCharsets.UTF_8)));
        }
        kafkaTemplate.send(record).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
    }
}
