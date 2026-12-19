package com.scaleflow.notification.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InvalidTemplateException extends BaseDomainException {
    public InvalidTemplateException(String message) {
        super("INVALID_TEMPLATE", message, HttpStatus.BAD_REQUEST);
    }
}
