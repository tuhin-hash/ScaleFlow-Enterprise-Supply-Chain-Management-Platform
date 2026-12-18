package com.scaleflow.payment.dto;

import com.scaleflow.payment.domain.*;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public enum SimulationMode {
        SUCCESS,
        DECLINED,
        TIMEOUT,
        FAILURE
    }

    public record CreatePaymentRequest(
            @NotNull UUID orderId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @Size(min = 3, max = 3) String currency,
            @NotNull PaymentMethod paymentMethod,
            SimulationMode simulationMode
    ) {
    }

    public record RefundRequest(
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @Size(max = 500) String reason,
            SimulationMode simulationMode
    ) {
    }

    public record PaymentResponse(
            UUID id,
            String paymentReference,
            UUID orderId,
            UUID userId,
            BigDecimal amount,
            String currency,
            PaymentStatus status,
            PaymentMethod paymentMethod,
            String providerReference,
            String idempotencyKey,
            String failureReason,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record PaymentTransactionResponse(
            UUID id,
            UUID paymentId,
            TransactionType transactionType,
            TransactionStatus transactionStatus,
            BigDecimal amount,
            String providerResponse,
            Instant createdAt
    ) {
    }

    public record RefundResponse(
            UUID id,
            UUID paymentId,
            String refundReference,
            BigDecimal amount,
            RefundStatus status,
            String idempotencyKey,
            String reason,
            Instant createdAt
    ) {
    }
}
