package com.scaleflow.common.exception;

import org.springframework.http.HttpStatus;

public class DuplicateResourceException extends BaseDomainException {
    public DuplicateResourceException(String message) {
        super("DUPLICATE_RESOURCE", message, HttpStatus.CONFLICT);
    }
}
