package com.scaleflow.order.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InventoryUnavailableException extends BaseDomainException {
    public InventoryUnavailableException(String message) {
        super("INVENTORY_UNAVAILABLE", message, HttpStatus.SERVICE_UNAVAILABLE);
    }
}
