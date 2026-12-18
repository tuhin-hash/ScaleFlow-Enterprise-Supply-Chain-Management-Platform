package com.scaleflow.order.client;

import com.scaleflow.order.client.PaymentClientDtos.PaymentResult;
import com.scaleflow.order.client.PaymentClientDtos.ProcessPaymentPayload;
import com.scaleflow.order.client.PaymentClientDtos.RefundPaymentPayload;
import com.scaleflow.order.client.PaymentClientDtos.RefundResult;

import java.util.UUID;

/**
 * Abstraction for communicating with Payment Simulation Service over REST.
 */
public interface PaymentClient {

    PaymentResult processPayment(ProcessPaymentPayload payload, String idempotencyKey, String bearerToken);

    RefundResult refundPayment(UUID paymentId, RefundPaymentPayload payload, String idempotencyKey, String bearerToken);
}
