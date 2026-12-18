package com.scaleflow.payment.provider;

import com.scaleflow.payment.domain.PaymentMethod;
import com.scaleflow.payment.dto.PaymentDtos.SimulationMode;
import com.scaleflow.payment.exception.PaymentTimeoutException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Deterministic simulated payment provider for development and automated testing.
 * Never processes real money or stores sensitive card/banking credentials.
 */
@Component
public class SimulatedPaymentProvider implements PaymentProvider {

    @Override
    public ProviderResult charge(
            UUID orderId,
            BigDecimal amount,
            String currency,
            PaymentMethod method,
            SimulationMode mode
    ) {
        SimulationMode effective = mode != null ? mode : SimulationMode.SUCCESS;
        return switch (effective) {
            case SUCCESS -> new ProviderResult(
                    true,
                    "SIM-CHG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                    "Simulated charge approved via " + method
            );
            case DECLINED -> new ProviderResult(
                    false,
                    "SIM-DEC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                    "Payment declined by simulated issuer"
            );
            case TIMEOUT -> throw new PaymentTimeoutException("Simulated payment provider timed out");
            case FAILURE -> new ProviderResult(
                    false,
                    null,
                    "Simulated payment processing failure"
            );
        };
    }

    @Override
    public ProviderResult refund(
            String providerReference,
            BigDecimal amount,
            String currency,
            SimulationMode mode
    ) {
        SimulationMode effective = mode != null ? mode : SimulationMode.SUCCESS;
        return switch (effective) {
            case SUCCESS -> new ProviderResult(
                    true,
                    "SIM-REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                    "Simulated refund approved for " + providerReference
            );
            case TIMEOUT -> throw new PaymentTimeoutException("Simulated refund provider timed out");
            case DECLINED, FAILURE -> new ProviderResult(
                    false,
                    null,
                    "Simulated refund failed"
            );
        };
    }
}
