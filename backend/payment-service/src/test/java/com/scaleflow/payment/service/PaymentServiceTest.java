package com.scaleflow.payment.service;

import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.payment.domain.*;
import com.scaleflow.payment.dto.PaymentDtos.*;
import com.scaleflow.payment.exception.IdempotencyConflictException;
import com.scaleflow.payment.exception.InvalidPaymentStateException;
import com.scaleflow.payment.exception.PaymentTimeoutException;
import com.scaleflow.payment.provider.SimulatedPaymentProvider;
import com.scaleflow.payment.repository.PaymentRepository;
import com.scaleflow.payment.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentTransactionRepository transactionRepository;
    @Mock
    private PaymentTxHelper txHelper;
    @Mock
    private EventPublisher eventPublisher;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(
                paymentRepository,
                transactionRepository,
                txHelper,
                new SimulatedPaymentProvider(),
                eventPublisher
        );
    }

    @Test
    void lifecycleTransitionsFollowStateMachine() {
        assertThat(PaymentStatus.INITIATED.canTransitionTo(PaymentStatus.PROCESSING)).isTrue();
        assertThat(PaymentStatus.PROCESSING.canTransitionTo(PaymentStatus.SUCCEEDED)).isTrue();
        assertThat(PaymentStatus.SUCCEEDED.canTransitionTo(PaymentStatus.PARTIALLY_REFUNDED)).isTrue();
        assertThat(PaymentStatus.SUCCEEDED.canTransitionTo(PaymentStatus.REFUNDED)).isTrue();
        assertThat(PaymentStatus.FAILED.canTransitionTo(PaymentStatus.SUCCEEDED)).isFalse();
        assertThat(PaymentStatus.REFUNDED.canTransitionTo(PaymentStatus.PARTIALLY_REFUNDED)).isFalse();
    }

    @Test
    void processPayment_successDeclinedTimeoutAndFailure() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        when(txHelper.findByIdempotencyKey(eq(userId), any())).thenReturn(Optional.empty());
        when(txHelper.initiatePayment(any())).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.transitionTo(PaymentStatus.PROCESSING, null, null);
            return p;
        });
        when(txHelper.completePayment(any(), anyBoolean(), any(), any())).thenAnswer(inv -> {
            Payment p = new Payment(inv.getArgument(0), "PAY-1", orderId, userId, new BigDecimal("100.00"), "USD", PaymentMethod.SIMULATED_CARD, "k", "h");
            p.transitionTo(PaymentStatus.PROCESSING, null, null);
            boolean ok = inv.getArgument(1);
            p.transitionTo(ok ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED, inv.getArgument(2), ok ? null : inv.getArgument(3));
            return p;
        });
        when(txHelper.toResponse(any())).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            return new PaymentResponse(p.getId(), p.getPaymentReference(), p.getOrderId(), p.getUserId(), p.getAmount(), p.getCurrency(), p.getStatus(), p.getPaymentMethod(), p.getProviderReference(), p.getIdempotencyKey(), p.getFailureReason(), p.getCreatedAt(), p.getUpdatedAt());
        });

        var okRes = paymentService.processPayment(userId, "k-ok", new CreatePaymentRequest(orderId, new BigDecimal("100.00"), "USD", PaymentMethod.SIMULATED_CARD, SimulationMode.SUCCESS));
        assertThat(okRes.payment().status()).isEqualTo(PaymentStatus.SUCCEEDED);

        var decRes = paymentService.processPayment(userId, "k-dec", new CreatePaymentRequest(orderId, new BigDecimal("100.00"), "USD", PaymentMethod.SIMULATED_CARD, SimulationMode.DECLINED));
        assertThat(decRes.payment().status()).isEqualTo(PaymentStatus.FAILED);

        var failRes = paymentService.processPayment(userId, "k-fail", new CreatePaymentRequest(orderId, new BigDecimal("100.00"), "USD", PaymentMethod.SIMULATED_UPI, SimulationMode.FAILURE));
        assertThat(failRes.payment().status()).isEqualTo(PaymentStatus.FAILED);

        assertThatThrownBy(() -> paymentService.processPayment(
                userId, "k-to", new CreatePaymentRequest(orderId, new BigDecimal("100.00"), "USD", PaymentMethod.SIMULATED_CARD, SimulationMode.TIMEOUT)
        )).isInstanceOf(PaymentTimeoutException.class);
    }

    @Test
    void processPayment_duplicateKeyWithDifferentPayloadThrowsConflict() {
        UUID userId = UUID.randomUUID();
        Payment existing = new Payment(UUID.randomUUID(), "PAY-1", UUID.randomUUID(), userId, BigDecimal.TEN, "USD", PaymentMethod.SIMULATED_CARD, "k1", "different-hash");
        when(txHelper.findByIdempotencyKey(userId, "k1")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> paymentService.processPayment(
                userId, "k1", new CreatePaymentRequest(UUID.randomUUID(), BigDecimal.TEN, "USD", PaymentMethod.SIMULATED_CARD, SimulationMode.SUCCESS)
        )).isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void refundPayment_preventsOverRefundAndHandlesFailureSafely() {
        UUID userId = UUID.randomUUID();
        UUID payId = UUID.randomUUID();
        Payment payment = new Payment(payId, "PAY-1", UUID.randomUUID(), userId, new BigDecimal("100.00"), "USD", PaymentMethod.SIMULATED_CARD, "k1", "h1");
        payment.transitionTo(PaymentStatus.PROCESSING, null, null);
        payment.transitionTo(PaymentStatus.SUCCEEDED, "SIM-CHG-1", null);

        when(paymentRepository.findById(payId)).thenReturn(Optional.of(payment));
        when(txHelper.findRefundByIdempotencyKey(eq(payId), any())).thenReturn(Optional.empty());
        when(txHelper.getSuccessfulRefundTotal(payId)).thenReturn(new BigDecimal("60.00"));

        // Over-refund rejected (60 + 50 > 100)
        assertThatThrownBy(() -> paymentService.refundPayment(
                payId, userId, false, "ref-over", new RefundRequest(new BigDecimal("50.00"), "Too much", SimulationMode.SUCCESS)
        )).isInstanceOf(InvalidPaymentStateException.class);

        // Refund failure recorded without altering payment status
        when(txHelper.recordRefund(eq(payId), any(), eq(false), eq("ref-fail"), any(), any(), any(), eq(true)))
                .thenReturn(new Refund(UUID.randomUUID(), payId, "REF-1", new BigDecimal("40.00"), RefundStatus.FAILED, "ref-fail", "h", "err"));
        when(txHelper.toRefundResponse(any())).thenAnswer(inv -> {
            Refund r = inv.getArgument(0);
            return new RefundResponse(r.getId(), r.getPaymentId(), r.getRefundReference(), r.getAmount(), r.getStatus(), r.getIdempotencyKey(), r.getReason(), r.getCreatedAt());
        });

        RefundResponse failedRef = paymentService.refundPayment(
                payId, userId, false, "ref-fail", new RefundRequest(new BigDecimal("40.00"), "Cancel", SimulationMode.FAILURE)
        );
        assertThat(failedRef.status()).isEqualTo(RefundStatus.FAILED);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }
}
