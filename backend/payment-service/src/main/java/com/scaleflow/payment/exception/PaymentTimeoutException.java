package com.scaleflow.payment.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class PaymentTimeoutException extends BaseDomainException {
    public PaymentTimeoutException(String message) {
        super("PAYMENT_TIMEOUT", message, HttpStatus.GATEWAY_TIMEOUT);
    }
}
