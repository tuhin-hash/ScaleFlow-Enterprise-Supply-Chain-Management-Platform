package com.scaleflow.order.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InvalidOrderStateException extends BaseDomainException {
    public InvalidOrderStateException(String message) {
        super("INVALID_ORDER_STATE", message, HttpStatus.CONFLICT);
    }
}
