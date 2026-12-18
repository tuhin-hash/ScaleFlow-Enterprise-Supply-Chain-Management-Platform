package com.scaleflow.payment.controller;

import com.scaleflow.payment.domain.PaymentMethod;
import com.scaleflow.payment.domain.PaymentStatus;
import com.scaleflow.payment.domain.RefundStatus;
import com.scaleflow.payment.dto.PaymentDtos.CreatePaymentRequest;
import com.scaleflow.payment.dto.PaymentDtos.RefundRequest;
import com.scaleflow.payment.dto.PaymentDtos.SimulationMode;
import com.scaleflow.payment.exception.IdempotencyConflictException;
import com.scaleflow.payment.service.PaymentService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real PostgreSQL 14 integration test for payment-service (scaleflow_payments).
 */
@Tag("postgres")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest
class PaymentPostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PaymentService paymentService;

    @Test
    void flywayMigrationsCreatedPaymentsTablesOnPostgres() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );
        assertThat(tables).contains("payments", "payment_transactions", "refunds", "flyway_schema_history");
    }

    @Test
    void paymentIdempotencyTransactionsAndRefundWorkOnRealPostgres() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String idemKey = "pg-pay-" + UUID.randomUUID();

        try {
            var res = paymentService.processPayment(
                    userId,
                    idemKey,
                    new CreatePaymentRequest(orderId, new BigDecimal("85.00"), "USD", PaymentMethod.SIMULATED_UPI, SimulationMode.SUCCESS)
            );
            assertThat(res.created()).isTrue();
            assertThat(res.payment().status()).isEqualTo(PaymentStatus.SUCCEEDED);

            // Different payload with same idempotency key throws conflict
            assertThatThrownBy(() -> paymentService.processPayment(
                    userId,
                    idemKey,
                    new CreatePaymentRequest(orderId, new BigDecimal("99.00"), "USD", PaymentMethod.SIMULATED_UPI, SimulationMode.SUCCESS)
            )).isInstanceOf(IdempotencyConflictException.class);

            var txs = paymentService.getTransactions(res.payment().id(), userId, false);
            assertThat(txs).hasSize(2);

            var refund = paymentService.refundPayment(
                    res.payment().id(),
                    userId,
                    false,
                    "pg-ref-" + UUID.randomUUID(),
                    new RefundRequest(new BigDecimal("85.00"), "PG refund test", SimulationMode.SUCCESS)
            );
            assertThat(refund.status()).isEqualTo(RefundStatus.SUCCEEDED);
            assertThat(paymentService.getById(res.payment().id(), userId, false).status()).isEqualTo(PaymentStatus.REFUNDED);
        } finally {
            jdbcTemplate.update("DELETE FROM payments WHERE user_id = ?", userId);
        }
    }
}
