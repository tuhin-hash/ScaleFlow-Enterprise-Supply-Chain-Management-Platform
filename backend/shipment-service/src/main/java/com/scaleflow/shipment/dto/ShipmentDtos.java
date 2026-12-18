package com.scaleflow.shipment.dto;

import com.scaleflow.shipment.domain.ReceiptStatus;
import com.scaleflow.shipment.domain.ShipmentStatus;
import com.scaleflow.shipment.domain.ShipmentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ShipmentDtos {

    private ShipmentDtos() {
    }

    public record CreateShipmentRequest(
            @NotNull ShipmentType shipmentType,
            UUID orderId,
            UUID purchaseOrderId,
            @NotBlank @Size(max = 300) String originAddress,
            @NotBlank @Size(max = 300) String destinationAddress,
            @NotBlank @Size(max = 120) String carrierName,
            @NotBlank @Size(max = 128) String trackingNumber,
            LocalDate estimatedDeliveryDate
    ) {
    }

    public record UpdateCarrierTrackingRequest(
            @NotBlank @Size(max = 120) String carrierName,
            @NotBlank @Size(max = 128) String trackingNumber,
            LocalDate estimatedDeliveryDate
    ) {
    }

    public record AdvanceStatusRequest(
            @NotNull ShipmentStatus newStatus,
            @Size(max = 200) String location,
            @NotBlank @Size(max = 500) String description
    ) {
    }

    public record InboundDeliveryRequest(
            @NotNull UUID warehouseId,
            @NotEmpty List<@Valid InboundDeliveryItem> items,
            @Size(max = 200) String location,
            @Size(max = 500) String notes
    ) {
    }

    public record InboundDeliveryItem(
            @NotNull UUID purchaseOrderItemId,
            @NotNull UUID productId,
            @Min(1) int quantityReceived
    ) {
    }

    public record TrackingEventResponse(
            UUID id,
            ShipmentStatus previousStatus,
            ShipmentStatus newStatus,
            String location,
            String description,
            Instant eventTimestamp
    ) {
    }

    public record ShipmentResponse(
            UUID id,
            String shipmentNumber,
            UUID orderId,
            UUID customerId,
            UUID purchaseOrderId,
            ShipmentType shipmentType,
            String originAddress,
            String destinationAddress,
            String carrierName,
            String trackingNumber,
            ShipmentStatus status,
            LocalDate estimatedDeliveryDate,
            LocalDate actualDeliveryDate,
            Instant createdAt,
            Instant updatedAt,
            List<TrackingEventResponse> trackingHistory
    ) {
    }

    public record InboundReceiptResponse(
            UUID receiptId,
            UUID shipmentId,
            UUID purchaseOrderId,
            UUID warehouseId,
            ReceiptStatus receiptStatus,
            String failureReason,
            ShipmentResponse shipment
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
