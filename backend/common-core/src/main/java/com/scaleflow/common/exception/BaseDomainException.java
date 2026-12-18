package com.scaleflow.common.exception;

import org.springframework.http.HttpStatus;

public abstract class BaseDomainException extends RuntimeException {

    private final String errorCode;
    private final HttpStatus status;

    protected BaseDomainException(String errorCode, String message, HttpStatus status) {
        super(message);
        this.errorCode = errorCode;
        this.status = status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
