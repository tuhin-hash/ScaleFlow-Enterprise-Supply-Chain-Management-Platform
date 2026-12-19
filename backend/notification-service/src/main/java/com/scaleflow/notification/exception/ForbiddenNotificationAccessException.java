package com.scaleflow.notification.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class ForbiddenNotificationAccessException extends BaseDomainException {
    public ForbiddenNotificationAccessException(String message) {
        super("FORBIDDEN", message, HttpStatus.FORBIDDEN);
    }
}
