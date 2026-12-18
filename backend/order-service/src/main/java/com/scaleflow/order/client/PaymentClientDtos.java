package com.scaleflow.order.client;

import java.math.BigDecimal;
import java.util.UUID;

public final class PaymentClientDtos {

    private PaymentClientDtos() {
    }

    public record ProcessPaymentPayload(
            UUID orderId,
            BigDecimal amount,
            String currency,
            String paymentMethod,
            String simulationMode
    ) {
    }

    public record PaymentResult(
            UUID id,
            String paymentReference,
            UUID orderId,
            BigDecimal amount,
            String status,
            String failureReason
    ) {
    }

    public record RefundPaymentPayload(
            BigDecimal amount,
            String reason,
            String simulationMode
    ) {
    }

    public record RefundResult(
            UUID id,
            UUID paymentId,
            String refundReference,
            BigDecimal amount,
            String status
    ) {
    }
}
