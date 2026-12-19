package com.scaleflow.notification.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.dto.NotificationDtos.NotificationEventRequest;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Consumes ScaleFlow domain events directly from Apache Kafka and delegates idempotently
 * to NotificationEventConsumer (backed by processed_notification_events deduplication).
 */
@Component
@ConditionalOnProperty(name = "scaleflow.kafka.enabled", havingValue = "true")
public class NotificationKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationKafkaListener.class);
    private static final TypeReference<DomainEvent<Map<String, Object>>> EVENT_TYPE_REF = new TypeReference<>() {};

    private final ObjectMapper objectMapper;
    private final NotificationEventConsumer eventConsumer;
    private final UUID opsRecipientId;

    public NotificationKafkaListener(
            ObjectMapper objectMapper,
            NotificationEventConsumer eventConsumer,
            @Value("${scaleflow.notification.ops-recipient-id:00000000-0000-0000-0000-000000000001}") String opsRecipientId
    ) {
        this.objectMapper = objectMapper;
        this.eventConsumer = eventConsumer;
        this.opsRecipientId = UUID.fromString(opsRecipientId);
    }

    @KafkaListener(
            topics = {
                    ScaleFlowTopics.INVENTORY_EVENTS,
                    ScaleFlowTopics.ORDER_EVENTS,
                    ScaleFlowTopics.PAYMENT_EVENTS,
                    ScaleFlowTopics.SUPPLIER_EVENTS,
                    ScaleFlowTopics.SHIPMENT_EVENTS,
                    ScaleFlowTopics.NOTIFICATION_EVENTS
            },
            groupId = "${scaleflow.kafka.consumer.group-id:notification-service}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onEvent(ConsumerRecord<String, String> record) {
        String headerCorrId = readHeader(record, "correlationId");
        try {
            if (headerCorrId != null && !headerCorrId.isBlank()) {
                MDC.put("correlationId", headerCorrId);
            }

            DomainEvent<Map<String, Object>> event;
            try {
                event = objectMapper.readValue(record.value(), EVENT_TYPE_REF);
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Malformed domain event JSON on topic " + record.topic(), ex);
            }

            if (event.eventId() == null || event.eventType() == null || event.eventType().isBlank()) {
                throw new IllegalArgumentException("Missing required eventId/eventType on topic " + record.topic());
            }

            if (event.correlationId() != null && !event.correlationId().isBlank()) {
                MDC.put("correlationId", event.correlationId());
            }

            String normalizedType = event.eventType().trim().toLowerCase();
            if (!DomainNotificationEventHandler.SUPPORTED_EVENT_TYPES.contains(normalizedType)) {
                log.debug("[NotificationKafkaListener] Ignoring non-notification eventType={} topic={} eventId={}",
                        normalizedType, record.topic(), event.eventId());
                return;
            }

            Map<String, Object> payload = event.payload() != null ? event.payload() : Map.of();
            UUID recipientId = extractRecipientId(payload);
            NotificationChannel channel = extractChannel(payload);

            eventConsumer.handleEvent(new NotificationEventRequest(
                    event.eventId(),
                    normalizedType,
                    recipientId,
                    null,
                    channel,
                    payload,
                    null
            ));

            log.info("[NotificationKafkaListener] Processed eventType={} eventId={} topic={} partition={} offset={}",
                    normalizedType, event.eventId(), record.topic(), record.partition(), record.offset());
        } finally {
            MDC.remove("correlationId");
        }
    }

    private UUID extractRecipientId(Map<String, Object> payload) {
        Object raw = payload.get("recipientId");
        if (raw != null && !String.valueOf(raw).isBlank()) {
            try {
                return UUID.fromString(String.valueOf(raw));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return opsRecipientId;
    }

    private NotificationChannel extractChannel(Map<String, Object> payload) {
        Object raw = payload.get("channel");
        if (raw != null && "EMAIL".equalsIgnoreCase(String.valueOf(raw))) {
            return NotificationChannel.EMAIL;
        }
        return NotificationChannel.IN_APP;
    }

    private String readHeader(ConsumerRecord<String, String> record, String key) {
        Header header = record.headers().lastHeader(key);
        return header != null ? new String(header.value(), StandardCharsets.UTF_8) : null;
    }
}
