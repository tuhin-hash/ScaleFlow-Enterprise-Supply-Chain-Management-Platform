package com.scaleflow.order.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InventoryReservationException extends BaseDomainException {
    public InventoryReservationException(String message, HttpStatus status) {
        super("INVENTORY_RESERVATION_FAILED", message, status);
    }
}
