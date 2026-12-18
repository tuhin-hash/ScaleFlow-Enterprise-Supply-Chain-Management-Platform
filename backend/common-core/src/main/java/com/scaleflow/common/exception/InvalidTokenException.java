package com.scaleflow.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidTokenException extends BaseDomainException {
    public InvalidTokenException(String message) {
        super("INVALID_TOKEN", message, HttpStatus.UNAUTHORIZED);
    }
}
