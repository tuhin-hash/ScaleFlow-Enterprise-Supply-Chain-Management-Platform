package com.scaleflow.shipment.exception;

import com.scaleflow.common.exception.BaseDomainException;
import org.springframework.http.HttpStatus;

public class DownstreamServiceException extends BaseDomainException {
    public DownstreamServiceException(String message, HttpStatus status) {
        super("DOWNSTREAM_SERVICE_ERROR", message, status);
    }
}
