package com.scaleflow.shipment.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InvalidShipmentStateException extends BaseDomainException {
    public InvalidShipmentStateException(String message) {
        super("INVALID_SHIPMENT_STATE", message, HttpStatus.CONFLICT);
    }
}
