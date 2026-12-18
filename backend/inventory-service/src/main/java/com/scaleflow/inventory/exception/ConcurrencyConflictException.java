package com.scaleflow.inventory.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class ConcurrencyConflictException extends BaseDomainException {
    public ConcurrencyConflictException(String message) {
        super("CONCURRENCY_CONFLICT", message, HttpStatus.CONFLICT);
    }
}
