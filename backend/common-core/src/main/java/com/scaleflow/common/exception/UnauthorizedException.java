package com.scaleflow.common.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedException extends BaseDomainException {
    public UnauthorizedException(String message) {
        super("UNAUTHORIZED", message, HttpStatus.UNAUTHORIZED);
    }
}
