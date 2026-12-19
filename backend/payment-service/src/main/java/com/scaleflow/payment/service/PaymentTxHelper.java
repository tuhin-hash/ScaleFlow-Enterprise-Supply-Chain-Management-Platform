package com.scaleflow.payment.service;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.common.outbox.OutboxService;
import com.scaleflow.payment.domain.*;
import com.scaleflow.payment.dto.PaymentDtos.PaymentResponse;
import com.scaleflow.payment.dto.PaymentDtos.PaymentTransactionResponse;
import com.scaleflow.payment.dto.PaymentDtos.RefundResponse;
import com.scaleflow.payment.repository.PaymentRepository;
import com.scaleflow.payment.repository.PaymentTransactionRepository;
import com.scaleflow.payment.repository.RefundRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class PaymentTxHelper {

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final RefundRepository refundRepository;
    private final OutboxService outboxService;

    public PaymentTxHelper(
            PaymentRepository paymentRepository,
            PaymentTransactionRepository transactionRepository,
            RefundRepository refundRepository,
            OutboxService outboxService
    ) {
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.refundRepository = refundRepository;
        this.outboxService = outboxService;
    }

    @Transactional(readOnly = true)
    public Optional<Payment> findByIdempotencyKey(UUID userId, String key) {
        return paymentRepository.findByUserIdAndIdempotencyKey(userId, key);
    }

    @Transactional(readOnly = true)
    public Optional<Refund> findRefundByIdempotencyKey(UUID paymentId, String key) {
        return refundRepository.findByPaymentIdAndIdempotencyKey(paymentId, key);
    }

    @Transactional(readOnly = true)
    public BigDecimal getSuccessfulRefundTotal(UUID paymentId) {
        return refundRepository.sumAmountByPaymentIdAndStatus(paymentId, RefundStatus.SUCCEEDED);
    }

    @Transactional
    public Payment initiatePayment(Payment payment) {
        payment.transitionTo(PaymentStatus.PROCESSING, null, null);
        Payment saved = paymentRepository.saveAndFlush(payment);
        transactionRepository.save(new PaymentTransaction(
                saved.getId(),
                TransactionType.CHARGE,
                TransactionStatus.INITIATED,
                saved.getAmount(),
                "Payment initiated"
        ));
        return saved;
    }

    @Transactional
    public Payment completePayment(UUID paymentId, boolean succeeded, String providerRef, String message) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
        PaymentStatus next = succeeded ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED;
        String failureReason = succeeded ? null : message;
        payment.transitionTo(next, providerRef, failureReason);
        Payment saved = paymentRepository.saveAndFlush(payment);

        transactionRepository.save(new PaymentTransaction(
                saved.getId(),
                TransactionType.CHARGE,
                succeeded ? TransactionStatus.SUCCEEDED : TransactionStatus.FAILED,
                saved.getAmount(),
                message
        ));

        String eventType = succeeded ? "payment.completed" : "payment.failed";
        outboxService.enqueue(
                ScaleFlowTopics.PAYMENT_EVENTS,
                DomainEvent.of(
                        eventType,
                        "PAYMENT",
                        saved.getId().toString(),
                        MDC.get("correlationId"),
                        saved.getOrderId().toString(),
                        "payment-service",
                        Map.of(
                                "paymentId", saved.getId().toString(),
                                "orderId", saved.getOrderId().toString(),
                                "recipientId", saved.getUserId().toString(),
                                "status", saved.getStatus().name(),
                                "reason", failureReason != null ? failureReason : ""
                        )
                )
        );
        return saved;
    }

    @Transactional
    public Refund recordRefund(
            UUID paymentId,
            BigDecimal amount,
            boolean succeeded,
            String idempotencyKey,
            String requestHash,
            String reason,
            String providerResponse,
            boolean fullRefund
    ) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

        Refund refund = new Refund(
                UUID.randomUUID(),
                paymentId,
                "REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                amount,
                succeeded ? RefundStatus.SUCCEEDED : RefundStatus.FAILED,
                idempotencyKey,
                requestHash,
                reason
        );
        Refund savedRefund = refundRepository.saveAndFlush(refund);

        transactionRepository.save(new PaymentTransaction(
                paymentId,
                TransactionType.REFUND,
                succeeded ? TransactionStatus.SUCCEEDED : TransactionStatus.FAILED,
                amount,
                providerResponse
        ));

        if (succeeded) {
            PaymentStatus next = fullRefund ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
            payment.transitionTo(next, null, null);
            paymentRepository.saveAndFlush(payment);
        }

        String eventType = succeeded ? "payment.refunded" : "payment.refund_failed";
        outboxService.enqueue(
                ScaleFlowTopics.PAYMENT_EVENTS,
                DomainEvent.of(
                        eventType,
                        "PAYMENT",
                        payment.getId().toString(),
                        MDC.get("correlationId"),
                        savedRefund.getId().toString(),
                        "payment-service",
                        Map.of(
                                "paymentId", paymentId.toString(),
                                "orderId", payment.getOrderId().toString(),
                                "refundId", savedRefund.getId().toString(),
                                "recipientId", payment.getUserId().toString(),
                                "status", savedRefund.getStatus().name()
                        )
                )
        );

        return savedRefund;
    }

    public PaymentResponse toResponse(Payment p) {
        return new PaymentResponse(
                p.getId(),
                p.getPaymentReference(),
                p.getOrderId(),
                p.getUserId(),
                p.getAmount(),
                p.getCurrency(),
                p.getStatus(),
                p.getPaymentMethod(),
                p.getProviderReference(),
                p.getIdempotencyKey(),
                p.getFailureReason(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }

    public PaymentTransactionResponse toTxResponse(PaymentTransaction t) {
        return new PaymentTransactionResponse(
                t.getId(),
                t.getPaymentId(),
                t.getTransactionType(),
                t.getTransactionStatus(),
                t.getAmount(),
                t.getProviderResponse(),
                t.getCreatedAt()
        );
    }

    public RefundResponse toRefundResponse(Refund r) {
        return new RefundResponse(
                r.getId(),
                r.getPaymentId(),
                r.getRefundReference(),
                r.getAmount(),
                r.getStatus(),
                r.getIdempotencyKey(),
                r.getReason(),
                r.getCreatedAt()
        );
    }
}
