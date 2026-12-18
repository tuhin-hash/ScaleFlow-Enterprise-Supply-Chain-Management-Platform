package com.scaleflow.shipment.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class ForbiddenShipmentAccessException extends BaseDomainException {
    public ForbiddenShipmentAccessException(String message) {
        super("FORBIDDEN", message, HttpStatus.FORBIDDEN);
    }
}
