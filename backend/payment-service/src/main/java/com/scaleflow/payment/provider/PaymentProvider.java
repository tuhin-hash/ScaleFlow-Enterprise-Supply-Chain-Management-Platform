package com.scaleflow.payment.provider;

import com.scaleflow.payment.domain.PaymentMethod;
import com.scaleflow.payment.dto.PaymentDtos.SimulationMode;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Abstraction for payment execution and refunds.
 * NOTE: ScaleFlow Stage 4 uses SimulatedPaymentProvider; no real money or external gateway is invoked.
 */
public interface PaymentProvider {

    ProviderResult charge(
            UUID orderId,
            BigDecimal amount,
            String currency,
            PaymentMethod method,
            SimulationMode mode
    );

    ProviderResult refund(
            String providerReference,
            BigDecimal amount,
            String currency,
            SimulationMode mode
    );

    record ProviderResult(
            boolean succeeded,
            String providerReference,
            String message
    ) {
    }
}
