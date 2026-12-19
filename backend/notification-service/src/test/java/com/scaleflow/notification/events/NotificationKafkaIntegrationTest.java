package com.scaleflow.notification.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.ScaleFlowTopics;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real Apache Kafka 4.1.2 + PostgreSQL 14.23 integration test verifying all 5 Stage 7
 * end-to-end notification flows, duplicate event deduplication, and Dead Letter Topic routing.
 */
@Tag("postgres")
@Tag("kafka")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest(properties = {
        "scaleflow.kafka.consumer.group-id=notification-it-group"
})
class NotificationKafkaIntegrationTest {

    private static final UUID OPS_RECIPIENT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void allFiveEndToEndFlowsDeduplicationAndDltRoutingWorkAgainstRealKafka() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID orderConfirmedEvtId = UUID.randomUUID();
        UUID paymentFailedEvtId = UUID.randomUUID();
        UUID lowStockEvtId = UUID.randomUUID();
        UUID poAckEvtId = UUID.randomUUID();
        UUID shipmentDeliveredEvtId = UUID.randomUUID();
        String poisonMarker = "poison-payload-" + UUID.randomUUID();

        List<UUID> eventIds = List.of(
                orderConfirmedEvtId, paymentFailedEvtId, lowStockEvtId, poAckEvtId, shipmentDeliveredEvtId
        );

        try {
            // 1. Order confirmation -> Kafka -> Notification (and duplicate delivery!)
            publish(ScaleFlowTopics.ORDER_EVENTS, orderConfirmedEvtId, "order.confirmed", "ORDER",
                    "order-service", Map.of("orderId", UUID.randomUUID().toString(), "orderNumber", "ORD-E2E-1", "recipientId", customerId.toString()));
            // Duplicate event with identical eventId must NOT create a duplicate notification
            publish(ScaleFlowTopics.ORDER_EVENTS, orderConfirmedEvtId, "order.confirmed", "ORDER",
                    "order-service", Map.of("orderId", UUID.randomUUID().toString(), "orderNumber", "ORD-E2E-1", "recipientId", customerId.toString()));

            // 2. Payment failure -> Kafka -> Notification
            publish(ScaleFlowTopics.PAYMENT_EVENTS, paymentFailedEvtId, "payment.failed", "PAYMENT",
                    "payment-service", Map.of("paymentId", UUID.randomUUID().toString(), "orderId", UUID.randomUUID().toString(), "recipientId", customerId.toString()));

            // 3. Inventory low stock -> Kafka -> Notification (ops recipient)
            publish(ScaleFlowTopics.INVENTORY_EVENTS, lowStockEvtId, "inventory.low-stock", "INVENTORY",
                    "inventory-service", Map.of("productId", UUID.randomUUID().toString(), "availableQty", 2));

            // 4. Purchase order acknowledgement -> Kafka -> Notification (ops recipient)
            publish(ScaleFlowTopics.SUPPLIER_EVENTS, poAckEvtId, "purchase-order.acknowledged", "PURCHASE_ORDER",
                    "supplier-service", Map.of("purchaseOrderId", UUID.randomUUID().toString()));

            // 5. Shipment delivered -> Kafka -> Notification
            publish(ScaleFlowTopics.SHIPMENT_EVENTS, shipmentDeliveredEvtId, "shipment.delivered", "SHIPMENT",
                    "shipment-service", Map.of("shipmentId", UUID.randomUUID().toString(), "recipientId", customerId.toString()));

            // Poison-pill malformed JSON -> routed directly to notification.events.dlt
            kafkaTemplate.send(ScaleFlowTopics.NOTIFICATION_EVENTS, "bad-key", "{not-json:" + poisonMarker).get(5, TimeUnit.SECONDS);

            // Wait for real Kafka listener to process all 5 flows into PostgreSQL
            long deadline = System.currentTimeMillis() + 20_000;
            while (System.currentTimeMillis() < deadline) {
                Integer processed = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM processed_notification_events WHERE event_id IN (?, ?, ?, ?, ?)",
                        Integer.class,
                        orderConfirmedEvtId, paymentFailedEvtId, lowStockEvtId, poAckEvtId, shipmentDeliveredEvtId
                );
                if (processed != null && processed == 5) {
                    break;
                }
                Thread.sleep(300L);
            }

            // Assert exactly 1 notification per eventId (duplicate order.confirmed deduplicated!)
            for (UUID evtId : eventIds) {
                Integer count = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM notifications WHERE idempotency_key = ?",
                        Integer.class,
                        "evt:" + evtId
                );
                assertThat(count).as("Expected exactly 1 notification for event %s", evtId).isEqualTo(1);
            }

            // Verify customer received order.confirmed, payment.failed, shipment.delivered
            Integer customerCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM notifications WHERE recipient_id = ?",
                    Integer.class,
                    customerId
            );
            assertThat(customerCount).isEqualTo(3);

            // Verify ops recipient received inventory.low-stock and purchase-order.acknowledged
            Integer opsCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND idempotency_key IN (?, ?)",
                    Integer.class,
                    OPS_RECIPIENT, "evt:" + lowStockEvtId, "evt:" + poAckEvtId
            );
            assertThat(opsCount).isEqualTo(2);

            // Verify poison pill landed on notification.events.dlt
            Properties props = new Properties();
            props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
            props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlt-verify-" + UUID.randomUUID());
            props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
            props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
            props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
            boolean sawPoisonInDlt = false;
            try (KafkaConsumer<String, String> dltConsumer = new KafkaConsumer<>(props)) {
                dltConsumer.subscribe(List.of(ScaleFlowTopics.dltTopic(ScaleFlowTopics.NOTIFICATION_EVENTS)));
                long dltDeadline = System.currentTimeMillis() + 10_000;
                while (System.currentTimeMillis() < dltDeadline && !sawPoisonInDlt) {
                    ConsumerRecords<String, String> recs = dltConsumer.poll(Duration.ofMillis(400));
                    for (ConsumerRecord<String, String> r : recs) {
                        if (r.value() != null && r.value().contains(poisonMarker)) {
                            sawPoisonInDlt = true;
                            break;
                        }
                    }
                }
            }
            assertThat(sawPoisonInDlt).as("Malformed message should route to notification.events.dlt").isTrue();
        } finally {
            for (UUID evtId : eventIds) {
                jdbcTemplate.update("DELETE FROM processed_notification_events WHERE event_id = ?", evtId);
                jdbcTemplate.update("DELETE FROM notifications WHERE idempotency_key = ?", "evt:" + evtId);
            }
        }
    }

    private void publish(String topic, UUID eventId, String eventType, String aggType, String producer, Map<String, Object> payload) throws Exception {
        DomainEvent<Map<String, Object>> event = new DomainEvent<>(
                eventId, eventType, "1.0", UUID.randomUUID().toString(), aggType,
                "corr-" + eventId, null, Instant.now(), producer, payload
        );
        kafkaTemplate.send(topic, event.aggregateId(), objectMapper.writeValueAsString(event)).get(5, TimeUnit.SECONDS);
    }
}
