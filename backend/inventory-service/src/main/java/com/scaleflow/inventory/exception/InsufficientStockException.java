package com.scaleflow.inventory.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InsufficientStockException extends BaseDomainException {
    public InsufficientStockException(String message) {
        super("INSUFFICIENT_STOCK", message, HttpStatus.CONFLICT);
    }
}
