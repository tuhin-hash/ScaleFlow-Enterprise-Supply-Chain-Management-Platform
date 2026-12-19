package com.scaleflow.order.controller;

import com.scaleflow.order.domain.Order;
import com.scaleflow.order.domain.OrderItem;
import com.scaleflow.order.domain.OrderStatus;
import com.scaleflow.order.repository.OrderRepository;
import com.scaleflow.order.service.OrderTxHelper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real PostgreSQL 14 integration test for order-service (scaleflow_orders).
 * Runs only when POSTGRES_PASSWORD is set in the environment.
 */
@Tag("postgres")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest(properties = {"scaleflow.outbox.dispatcher-enabled=false"})
class OrderPostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private OrderTxHelper txHelper;
    @Autowired
    private OrderRepository orderRepository;

    @Test
    void flywayMigrationsCreatedOrdersTablesOnPostgres() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );
        assertThat(tables).contains("orders", "order_items", "order_status_history", "flyway_schema_history");
    }

    @Test
    void orderPersistenceIdempotencyAndHistoryWorkOnRealPostgres() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String idemKey = "pg-idem-" + UUID.randomUUID();
        String orderNumber = "ORD-PG-" + orderId.toString().substring(0, 8).toUpperCase();

        try {
            Order order = new Order(orderId, orderNumber, userId, new BigDecimal("40.00"), new BigDecimal("40.00"), "USD", idemKey, "hash-1");
            OrderItem item = new OrderItem(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "PG-SKU", "PG Item", new BigDecimal("20.00"), 2, new BigDecimal("40.00"));
            order.addItem(item);

            txHelper.createPendingOrder(order);
            txHelper.markConfirmed(orderId, Map.of(item.getId(), UUID.randomUUID()));

            Order loaded = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
            assertThat(loaded.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
            assertThat(txHelper.toResponse(loaded).history()).hasSize(2);

            // Duplicate (user_id, idempotency_key) violates unique constraint
            Order duplicate = new Order(UUID.randomUUID(), "ORD-DUP-" + UUID.randomUUID().toString().substring(0, 6), userId, BigDecimal.TEN, BigDecimal.TEN, "USD", idemKey, "hash-2");
            assertThatThrownBy(() -> txHelper.createPendingOrder(duplicate))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbcTemplate.update("DELETE FROM orders WHERE user_id = ?", userId);
        }
    }
}
