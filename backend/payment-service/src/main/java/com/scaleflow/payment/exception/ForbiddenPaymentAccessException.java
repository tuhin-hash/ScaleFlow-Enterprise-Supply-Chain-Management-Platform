package com.scaleflow.payment.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class ForbiddenPaymentAccessException extends BaseDomainException {
    public ForbiddenPaymentAccessException(String message) {
        super("FORBIDDEN", message, HttpStatus.FORBIDDEN);
    }
}
