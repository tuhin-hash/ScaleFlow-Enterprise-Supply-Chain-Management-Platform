package com.scaleflow.order.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class PaymentProcessingException extends BaseDomainException {
    public PaymentProcessingException(String message, HttpStatus status) {
        super("PAYMENT_FAILED", message, status);
    }
}
