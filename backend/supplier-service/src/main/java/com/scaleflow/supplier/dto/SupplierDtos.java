package com.scaleflow.supplier.dto;

import com.scaleflow.supplier.domain.AvailabilityStatus;
import com.scaleflow.supplier.domain.PurchaseOrderStatus;
import com.scaleflow.supplier.domain.SupplierStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class SupplierDtos {

    private SupplierDtos() {
    }

    public record CreateSupplierRequest(
            @NotBlank @Size(max = 64) String supplierCode,
            @NotBlank @Size(max = 200) String companyName,
            @NotBlank @Size(max = 150) String contactPerson,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 40) String phone,
            @NotBlank @Size(max = 300) String address,
            @NotBlank @Size(max = 100) String city,
            @Size(max = 100) String state,
            @NotBlank @Size(max = 100) String country,
            @Size(max = 30) String postalCode
    ) {
    }

    public record UpdateSupplierRequest(
            @NotBlank @Size(max = 200) String companyName,
            @NotBlank @Size(max = 150) String contactPerson,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 40) String phone,
            @NotBlank @Size(max = 300) String address,
            @NotBlank @Size(max = 100) String city,
            @Size(max = 100) String state,
            @NotBlank @Size(max = 100) String country,
            @Size(max = 30) String postalCode
    ) {
    }

    public record SupplierResponse(
            UUID id,
            String supplierCode,
            String companyName,
            String contactPerson,
            String email,
            String phone,
            String address,
            String city,
            String state,
            String country,
            String postalCode,
            SupplierStatus status,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record AddSupplierProductRequest(
            @NotNull UUID productId,
            @NotBlank @Size(max = 64) String supplierSku,
            @NotNull @DecimalMin("0.00") BigDecimal unitCost,
            @Min(1) int minimumOrderQuantity,
            @Min(0) int leadTimeDays,
            AvailabilityStatus availabilityStatus
    ) {
    }

    public record UpdateSupplierProductRequest(
            @NotNull @DecimalMin("0.00") BigDecimal unitCost,
            @Min(1) int minimumOrderQuantity,
            @Min(0) int leadTimeDays,
            @NotNull AvailabilityStatus availabilityStatus
    ) {
    }

    public record SupplierProductResponse(
            UUID id,
            UUID supplierId,
            UUID productId,
            String supplierSku,
            BigDecimal unitCost,
            int minimumOrderQuantity,
            int leadTimeDays,
            AvailabilityStatus availabilityStatus,
            Instant createdAt
    ) {
    }

    public record CreatePurchaseOrderRequest(
            @NotNull UUID supplierId,
            LocalDate expectedDeliveryDate,
            @Size(min = 3, max = 3) String currency,
            @Size(max = 1000) String notes,
            @Valid List<PurchaseOrderItemInput> items
    ) {
    }

    public record PurchaseOrderItemInput(
            @NotNull UUID supplierProductId,
            @NotBlank @Size(max = 200) String productNameSnapshot,
            @Min(1) int quantityOrdered
    ) {
    }

    public record ReceiveItemsRequest(
            @NotEmpty List<@Valid ReceivedItemQuantity> items,
            @Size(max = 500) String notes
    ) {
    }

    public record ReceivedItemQuantity(
            @NotNull UUID purchaseOrderItemId,
            @Min(1) int quantityReceived
    ) {
    }

    public record StatusReasonRequest(
            @Size(max = 500) String reason
    ) {
    }

    public record PurchaseOrderItemResponse(
            UUID id,
            UUID productId,
            UUID supplierProductId,
            String productNameSnapshot,
            String supplierSkuSnapshot,
            BigDecimal unitCostSnapshot,
            int quantityOrdered,
            int quantityReceived,
            BigDecimal lineTotal
    ) {
    }

    public record PurchaseOrderHistoryResponse(
            UUID id,
            PurchaseOrderStatus previousStatus,
            PurchaseOrderStatus newStatus,
            String reason,
            Instant createdAt
    ) {
    }

    public record PurchaseOrderResponse(
            UUID id,
            String purchaseOrderNumber,
            UUID supplierId,
            PurchaseOrderStatus status,
            LocalDate orderDate,
            LocalDate expectedDeliveryDate,
            BigDecimal subtotal,
            BigDecimal totalAmount,
            String currency,
            String notes,
            Instant createdAt,
            Instant updatedAt,
            List<PurchaseOrderItemResponse> items,
            List<PurchaseOrderHistoryResponse> history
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
