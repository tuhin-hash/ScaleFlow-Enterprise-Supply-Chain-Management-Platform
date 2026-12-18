package com.scaleflow.payment.domain;

/**
 * Safe simulated payment method labels (never stores real card/bank credentials).
 */
public enum PaymentMethod {
    SIMULATED_CARD,
    SIMULATED_UPI,
    SIMULATED_BANK_TRANSFER
}
