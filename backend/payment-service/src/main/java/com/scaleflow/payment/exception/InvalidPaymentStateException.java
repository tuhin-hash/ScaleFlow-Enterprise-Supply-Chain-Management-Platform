package com.scaleflow.payment.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InvalidPaymentStateException extends BaseDomainException {
    public InvalidPaymentStateException(String message) {
        super("INVALID_PAYMENT_STATE", message, HttpStatus.CONFLICT);
    }
}
