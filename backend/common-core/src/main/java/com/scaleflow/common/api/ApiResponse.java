package com.scaleflow.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.List;

/**
 * Standard REST API envelope shared across all ScaleFlow microservices.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        T data,
        ApiError error,
        Instant timestamp,
        String correlationId,
        String path
) {
    public static <T> ApiResponse<T> ok(T data, String path) {
        return new ApiResponse<>(true, data, null, Instant.now(), MDC.get("correlationId"), path);
    }

    public static <T> ApiResponse<T> error(String code, String message, List<FieldValidationError> details, String path) {
        return new ApiResponse<>(
                false,
                null,
                new ApiError(code, message, details),
                Instant.now(),
                MDC.get("correlationId"),
                path
        );
    }

    public record ApiError(
            String code,
            String message,
            List<FieldValidationError> details
    ) {
    }

    public record FieldValidationError(
            String field,
            String issue
    ) {
    }
}
