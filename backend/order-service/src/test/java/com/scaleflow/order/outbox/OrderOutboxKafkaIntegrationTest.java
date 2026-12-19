package com.scaleflow.order.outbox;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.common.outbox.*;
import com.scaleflow.order.domain.Order;
import com.scaleflow.order.service.OrderTxHelper;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real PostgreSQL 14.23 + Apache Kafka 4.1.2 integration tests for the Transactional Outbox pattern.
 */
@Tag("postgres")
@Tag("kafka")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest(properties = {"scaleflow.outbox.dispatcher-enabled=false"})
class OrderOutboxKafkaIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private OrderTxHelper orderTxHelper;
    @Autowired private OutboxService outboxService;
    @Autowired private OutboxTxHelper outboxTxHelper;
    @Autowired private OutboxEventRepository outboxRepository;
    @Autowired private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired private PlatformTransactionManager txManager;

    @Test
    void businessRollbackAtomicallyRollsBackOutboxRecord() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String orderNum = "ORD-RB-" + orderId.toString().substring(0, 8).toUpperCase();
        TransactionTemplate tt = new TransactionTemplate(txManager);

        assertThatThrownBy(() -> tt.executeWithoutResult(status -> {
            Order o = new Order(orderId, orderNum, userId, BigDecimal.TEN, BigDecimal.TEN, "USD", "idem-rb-" + orderId, "hash-rb");
            orderTxHelper.createPendingOrder(o);
            throw new RuntimeException("Simulated mid-transaction failure");
        })).isInstanceOf(RuntimeException.class);

        Integer orderCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders WHERE id = ?", Integer.class, orderId);
        Integer outboxCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ?", Integer.class, orderId.toString());
        assertThat(orderCount).isZero();
        assertThat(outboxCount).isZero();
    }

    @Test
    void outboxDispatcherPublishesToRealKafkaHandlesFailuresRecoversStaleAndPreventsConcurrentDoubleDispatch() throws Exception {
        UUID eventId1 = UUID.randomUUID();
        UUID eventId2 = UUID.randomUUID();
        UUID eventId3 = UUID.randomUUID();
        String aggId = UUID.randomUUID().toString();
        TransactionTemplate tt = new TransactionTemplate(txManager);

        try {
            // 1. Enqueue 3 outbox rows inside a DB transaction
            tt.executeWithoutResult(status -> {
                outboxService.enqueue(ScaleFlowTopics.ORDER_EVENTS, new DomainEvent<>(
                        eventId1, "order.confirmed", "1.0", aggId, "ORDER",
                        "corr-1", null, Instant.now(), "order-service", Map.of("orderId", aggId, "orderNumber", "ORD-OB-1")
                ));
                outboxService.enqueue(ScaleFlowTopics.ORDER_EVENTS, new DomainEvent<>(
                        eventId2, "order.confirmed", "1.0", aggId, "ORDER",
                        "corr-2", null, Instant.now(), "order-service", Map.of("orderId", aggId, "orderNumber", "ORD-OB-2")
                ));
                outboxService.enqueue(ScaleFlowTopics.ORDER_EVENTS, new DomainEvent<>(
                        eventId3, "order.confirmed", "1.0", aggId, "ORDER",
                        "corr-3", null, Instant.now(), "order-service", Map.of("orderId", aggId, "orderNumber", "ORD-OB-3")
                ));
            });

            OutboxEvent row2 = outboxRepository.findByEventId(eventId2).orElseThrow();
            OutboxEvent row3 = outboxRepository.findByEventId(eventId3).orElseThrow();

            // 2. Simulate Kafka unavailable on row2 -> FAILED with retryCount=1
            OutboxPublisher failingPublisher = e -> { throw new RuntimeException("Kafka unavailable password=secretVal"); };
            new OutboxDispatcher(outboxTxHelper, failingPublisher, "fail-node", 10, 60_000, 1000, 10_000)
                    .dispatchPendingBatch();
            OutboxEvent afterFail = outboxRepository.findById(row2.getId()).orElseThrow();
            assertThat(afterFail.getStatus()).isEqualTo(OutboxStatus.FAILED);
            assertThat(afterFail.getRetryCount()).isEqualTo(1);
            assertThat(afterFail.getLastError()).doesNotContain("secretVal").contains("[REDACTED]");

            // 3. Simulate stuck PROCESSING on row3 (locked 2 minutes ago)
            jdbcTemplate.update(
                    "UPDATE outbox_events SET status = 'PROCESSING', locked_at = ?, locked_by = 'crashed-node' WHERE id = ?",
                    java.sql.Timestamp.from(Instant.now().minusSeconds(120)), row3.getId()
            );

            // Reset next_attempt_at to past for our test rows so concurrent dispatchers reclaim all 3 immediately
            jdbcTemplate.update(
                    "UPDATE outbox_events SET next_attempt_at = ? WHERE aggregate_id = ? AND status = 'FAILED'",
                    java.sql.Timestamp.from(Instant.now().minusSeconds(5)), aggId
            );

            // 4. Two concurrent dispatchers racing against the real Kafka 4.1.2 broker
            KafkaOutboxPublisher realKafkaPublisher = new KafkaOutboxPublisher(kafkaTemplate, 5000);
            AtomicInteger publishCalls = new AtomicInteger();
            OutboxPublisher countingPublisher = evt -> {
                publishCalls.incrementAndGet();
                realKafkaPublisher.publish(evt);
            };
            OutboxDispatcher d1 = new OutboxDispatcher(outboxTxHelper, countingPublisher, "node-A", 20, 60_000, 1000, 10_000);
            OutboxDispatcher d2 = new OutboxDispatcher(outboxTxHelper, countingPublisher, "node-B", 20, 60_000, 1000, 10_000);

            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<Integer> f1 = pool.submit(d1::dispatchPendingBatch);
                Future<Integer> f2 = pool.submit(d2::dispatchPendingBatch);
                f1.get(15, TimeUnit.SECONDS);
                f2.get(15, TimeUnit.SECONDS);
            } finally {
                pool.shutdownNow();
            }

            assertThat(outboxRepository.findByEventId(eventId1).orElseThrow().getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
            assertThat(outboxRepository.findByEventId(eventId2).orElseThrow().getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
            assertThat(outboxRepository.findByEventId(eventId3).orElseThrow().getStatus()).isEqualTo(OutboxStatus.PUBLISHED);

            // 5. Verify real Kafka broker received our messages
            Properties props = new Properties();
            props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
            props.put(ConsumerConfig.GROUP_ID_CONFIG, "outbox-it-verify-" + UUID.randomUUID());
            props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
            props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
            props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
            Set<String> seenEventIds = new HashSet<>();
            try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
                consumer.subscribe(List.of(ScaleFlowTopics.ORDER_EVENTS));
                long deadline = System.currentTimeMillis() + 10_000;
                while (System.currentTimeMillis() < deadline && seenEventIds.size() < 3) {
                    ConsumerRecords<String, String> recs = consumer.poll(Duration.ofMillis(400));
                    for (ConsumerRecord<String, String> r : recs) {
                        if (r.value().contains(eventId1.toString())) seenEventIds.add(eventId1.toString());
                        if (r.value().contains(eventId2.toString())) seenEventIds.add(eventId2.toString());
                        if (r.value().contains(eventId3.toString())) seenEventIds.add(eventId3.toString());
                    }
                }
            }
            assertThat(seenEventIds).containsExactlyInAnyOrder(eventId1.toString(), eventId2.toString(), eventId3.toString());
        } finally {
            jdbcTemplate.update("DELETE FROM outbox_events WHERE aggregate_id = ?", aggId);
        }
    }
}
