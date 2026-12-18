package com.scaleflow.common.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends BaseDomainException {
    public ResourceNotFoundException(String message) {
        super("RESOURCE_NOT_FOUND", message, HttpStatus.NOT_FOUND);
    }
}
