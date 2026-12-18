package com.scaleflow.inventory.dto;

import com.scaleflow.inventory.domain.ReservationStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record CreateCategoryRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description
    ) {
    }

    public record CategoryResponse(
            UUID id,
            String code,
            String name,
            String description,
            Instant createdAt
    ) {
    }

    public record CreateProductRequest(
            @NotBlank @Size(max = 64) String sku,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 1000) String description,
            @NotNull UUID categoryId,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice
    ) {
    }

    public record UpdateProductRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 1000) String description,
            @NotNull UUID categoryId,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice,
            boolean active
    ) {
    }

    public record ProductResponse(
            UUID id,
            String sku,
            String name,
            String description,
            UUID categoryId,
            String categoryName,
            BigDecimal unitPrice,
            boolean active,
            Instant createdAt,
            Instant updatedAt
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

    public record CreateWarehouseRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 255) String location
    ) {
    }

    public record WarehouseResponse(
            UUID id,
            String code,
            String name,
            String location,
            boolean active,
            Instant createdAt
    ) {
    }

    public record StockAdjustmentRequest(
            @NotNull UUID productId,
            @NotNull UUID warehouseId,
            int delta,
            @Min(0) Integer reorderThreshold
    ) {
    }

    public record ReserveStockRequest(
            @NotNull UUID orderId,
            @NotNull UUID productId,
            @NotNull UUID warehouseId,
            @Min(1) int quantity,
            @Min(1) @Max(1440) Integer ttlMinutes
    ) {
    }

    public record InventoryItemResponse(
            UUID id,
            UUID productId,
            UUID warehouseId,
            int availableQty,
            int reservedQty,
            int reorderThreshold,
            Long version,
            Instant updatedAt
    ) {
    }

    public record ProductInventorySummaryResponse(
            UUID productId,
            int totalAvailable,
            int totalReserved,
            List<InventoryItemResponse> warehouses
    ) {
    }

    public record ReservationResponse(
            UUID id,
            UUID orderId,
            UUID productId,
            UUID warehouseId,
            int quantity,
            ReservationStatus status,
            Instant expiresAt,
            Instant createdAt
    ) {
    }
}
