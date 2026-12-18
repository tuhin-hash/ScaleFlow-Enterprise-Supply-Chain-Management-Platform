package com.scaleflow.payment.service;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.payment.domain.Payment;
import com.scaleflow.payment.domain.PaymentStatus;
import com.scaleflow.payment.domain.Refund;
import com.scaleflow.payment.dto.PaymentDtos.*;
import com.scaleflow.payment.exception.ForbiddenPaymentAccessException;
import com.scaleflow.payment.exception.IdempotencyConflictException;
import com.scaleflow.payment.exception.InvalidPaymentStateException;
import com.scaleflow.payment.exception.PaymentTimeoutException;
import com.scaleflow.payment.provider.PaymentProvider;
import com.scaleflow.payment.provider.PaymentProvider.ProviderResult;
import com.scaleflow.payment.repository.PaymentRepository;
import com.scaleflow.payment.repository.PaymentTransactionRepository;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Service
public class PaymentService {

    public record PaymentCreationResult(PaymentResponse payment, boolean created) {
    }

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final PaymentTxHelper txHelper;
    private final PaymentProvider paymentProvider;
    private final EventPublisher eventPublisher;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentTransactionRepository transactionRepository,
            PaymentTxHelper txHelper,
            PaymentProvider paymentProvider,
            EventPublisher eventPublisher
    ) {
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.txHelper = txHelper;
        this.paymentProvider = paymentProvider;
        this.eventPublisher = eventPublisher;
    }

    public PaymentCreationResult processPayment(UUID userId, String idempotencyKey, CreatePaymentRequest request) {
        String normalizedKey = idempotencyKey.trim();
        String currency = (request.currency() != null && !request.currency().isBlank())
                ? request.currency().trim().toUpperCase()
                : "USD";
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        String requestHash = sha256(request.orderId() + "|" + amount.toPlainString() + "|" + currency + "|" + request.paymentMethod());

        Optional<Payment> existing = txHelper.findByIdempotencyKey(userId, normalizedKey);
        if (existing.isPresent()) {
            return new PaymentCreationResult(resolveIdempotentPayment(existing.get(), requestHash), false);
        }

        UUID paymentId = UUID.randomUUID();
        String paymentRef = "PAY-" + paymentId.toString().substring(0, 8).toUpperCase();
        Payment payment = new Payment(
                paymentId,
                paymentRef,
                request.orderId(),
                userId,
                amount,
                currency,
                request.paymentMethod(),
                normalizedKey,
                requestHash
        );

        try {
            payment = txHelper.initiatePayment(payment);
        } catch (DataIntegrityViolationException ex) {
            Payment concurrent = txHelper.findByIdempotencyKey(userId, normalizedKey)
                    .orElseThrow(() -> ex);
            return new PaymentCreationResult(resolveIdempotentPayment(concurrent, requestHash), false);
        }

        // Invoke simulated provider outside DB transaction
        try {
            ProviderResult result = paymentProvider.charge(
                    payment.getOrderId(),
                    payment.getAmount(),
                    payment.getCurrency(),
                    payment.getPaymentMethod(),
                    request.simulationMode()
            );

            Payment completed = txHelper.completePayment(
                    payment.getId(),
                    result.succeeded(),
                    result.providerReference(),
                    result.message()
            );

            String topic = result.succeeded() ? "payment.completed" : "payment.failed";
            eventPublisher.publish(topic, DomainEvent.of(topic, MDC.get("correlationId"), Map.of(
                    "paymentId", completed.getId().toString(),
                    "orderId", completed.getOrderId().toString(),
                    "status", completed.getStatus().name()
            )));

            return new PaymentCreationResult(txHelper.toResponse(completed), true);
        } catch (PaymentTimeoutException ex) {
            txHelper.completePayment(payment.getId(), false, null, ex.getMessage());
            eventPublisher.publish("payment.failed", DomainEvent.of("payment.failed", MDC.get("correlationId"), Map.of(
                    "paymentId", payment.getId().toString(),
                    "orderId", payment.getOrderId().toString(),
                    "reason", ex.getMessage()
            )));
            throw ex;
        }
    }

    public RefundResponse refundPayment(
            UUID paymentId,
            UUID requesterId,
            boolean isAdmin,
            String idempotencyKey,
            RefundRequest request
    ) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
        enforceOwnership(payment, requesterId, isAdmin);

        String normalizedKey = idempotencyKey.trim();
        BigDecimal refundAmount = request.amount().setScale(2, RoundingMode.HALF_UP);
        String requestHash = sha256(paymentId + "|" + refundAmount.toPlainString());

        Optional<Refund> existingRefund = txHelper.findRefundByIdempotencyKey(paymentId, normalizedKey);
        if (existingRefund.isPresent()) {
            Refund r = existingRefund.get();
            if (!r.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException("Refund Idempotency-Key already used with a different amount");
            }
            return txHelper.toRefundResponse(r);
        }

        if (payment.getStatus() != PaymentStatus.SUCCEEDED && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new InvalidPaymentStateException("Cannot refund payment in status " + payment.getStatus());
        }

        BigDecimal alreadyRefunded = txHelper.getSuccessfulRefundTotal(paymentId);
        BigDecimal nextTotal = alreadyRefunded.add(refundAmount);
        if (nextTotal.compareTo(payment.getAmount()) > 0) {
            throw new InvalidPaymentStateException(
                    "Refund amount exceeds remaining refundable balance: remaining="
                            + payment.getAmount().subtract(alreadyRefunded)
            );
        }

        ProviderResult result = paymentProvider.refund(
                payment.getProviderReference(),
                refundAmount,
                payment.getCurrency(),
                request.simulationMode()
        );

        boolean isFullRefund = nextTotal.compareTo(payment.getAmount()) == 0;
        Refund saved = txHelper.recordRefund(
                paymentId,
                refundAmount,
                result.succeeded(),
                normalizedKey,
                requestHash,
                request.reason(),
                result.message(),
                isFullRefund
        );

        String topic = result.succeeded() ? "payment.refunded" : "payment.refund_failed";
        eventPublisher.publish(topic, DomainEvent.of(topic, MDC.get("correlationId"), Map.of(
                "paymentId", paymentId.toString(),
                "refundId", saved.getId().toString(),
                "status", saved.getStatus().name()
        )));

        return txHelper.toRefundResponse(saved);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getById(UUID paymentId, UUID requesterId, boolean isAdmin) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
        enforceOwnership(payment, requesterId, isAdmin);
        return txHelper.toResponse(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getByOrderId(UUID orderId, UUID requesterId, boolean isAdmin) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for order: " + orderId));
        enforceOwnership(payment, requesterId, isAdmin);
        return txHelper.toResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentTransactionResponse> getTransactions(UUID paymentId, UUID requesterId, boolean isAdmin) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
        enforceOwnership(payment, requesterId, isAdmin);
        return transactionRepository.findAllByPaymentIdOrderByCreatedAtAsc(paymentId).stream()
                .map(txHelper::toTxResponse)
                .toList();
    }

    private PaymentResponse resolveIdempotentPayment(Payment existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException("Idempotency-Key already used with a different payment payload");
        }
        return txHelper.toResponse(existing);
    }

    private void enforceOwnership(Payment payment, UUID requesterId, boolean isAdmin) {
        if (!isAdmin && !payment.getUserId().equals(requesterId)) {
            throw new ForbiddenPaymentAccessException("You do not have permission to access this payment");
        }
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
