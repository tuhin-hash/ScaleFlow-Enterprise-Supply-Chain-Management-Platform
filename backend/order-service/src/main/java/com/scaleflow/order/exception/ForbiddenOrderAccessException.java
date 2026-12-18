package com.scaleflow.order.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class ForbiddenOrderAccessException extends BaseDomainException {
    public ForbiddenOrderAccessException(String message) {
        super("FORBIDDEN", message, HttpStatus.FORBIDDEN);
    }
}
