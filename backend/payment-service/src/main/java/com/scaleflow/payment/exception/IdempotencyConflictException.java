package com.scaleflow.payment.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class IdempotencyConflictException extends BaseDomainException {
    public IdempotencyConflictException(String message) {
        super("IDEMPOTENCY_CONFLICT", message, HttpStatus.CONFLICT);
    }
}
