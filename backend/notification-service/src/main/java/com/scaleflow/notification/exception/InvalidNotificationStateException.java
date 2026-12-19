package com.scaleflow.notification.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InvalidNotificationStateException extends BaseDomainException {
    public InvalidNotificationStateException(String message) {
        super("INVALID_NOTIFICATION_STATE", message, HttpStatus.CONFLICT);
    }
}
