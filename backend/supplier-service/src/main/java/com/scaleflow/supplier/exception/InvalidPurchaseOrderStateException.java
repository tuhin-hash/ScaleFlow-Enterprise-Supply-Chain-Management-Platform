package com.scaleflow.supplier.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class InvalidPurchaseOrderStateException extends BaseDomainException {
    public InvalidPurchaseOrderStateException(String message) {
        super("INVALID_PURCHASE_ORDER_STATE", message, HttpStatus.CONFLICT);
    }
}
