package com.scaleflow.order.dto;

import com.scaleflow.order.domain.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record CreateOrderRequest(
            @NotEmpty @Size(max = 50) List<@Valid OrderItemRequest> items,
            @Size(min = 3, max = 3) String currency,
            String paymentMethod,
            String simulationMode
    ) {
        public CreateOrderRequest(List<OrderItemRequest> items, String currency) {
            this(items, currency, null, null);
        }
    }

    public record OrderItemRequest(
            @NotNull UUID productId,
            @NotNull UUID warehouseId,
            @Min(1) @Max(10000) int quantity
    ) {
    }

    public record CancelOrderRequest(
            @Size(max = 500) String reason
    ) {
    }

    public record OrderItemResponse(
            UUID id,
            UUID productId,
            UUID warehouseId,
            String skuSnapshot,
            String productNameSnapshot,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal,
            UUID reservationId
    ) {
    }

    public record OrderStatusHistoryResponse(
            UUID id,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            String reason,
            Instant createdAt
    ) {
    }

    public record OrderResponse(
            UUID id,
            String orderNumber,
            UUID userId,
            OrderStatus status,
            BigDecimal subtotal,
            BigDecimal totalAmount,
            String currency,
            String idempotencyKey,
            String failureReason,
            boolean compensationRequired,
            Instant createdAt,
            Instant updatedAt,
            List<OrderItemResponse> items,
            List<OrderStatusHistoryResponse> history
    ) {
    }

    public record PageResponse<T>(
            List<T> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
