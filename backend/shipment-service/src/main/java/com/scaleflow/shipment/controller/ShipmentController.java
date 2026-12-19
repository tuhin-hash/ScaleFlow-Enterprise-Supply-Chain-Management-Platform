package com.scaleflow.shipment.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.shipment.domain.ShipmentStatus;
import com.scaleflow.shipment.domain.ShipmentType;
import com.scaleflow.shipment.dto.ShipmentDtos.*;
import com.scaleflow.shipment.service.ShipmentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shipments")
public class ShipmentController {

    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER')")
    public ResponseEntity<ApiResponse<ShipmentResponse>> create(
            @Valid @RequestBody CreateShipmentRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        String bearerToken = String.valueOf(authentication.getCredentials());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(shipmentService.createShipment(request, bearerToken), httpRequest.getRequestURI()));
    }

    @PutMapping("/{id}/carrier")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<ShipmentResponse>> updateCarrier(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCarrierTrackingRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(shipmentService.updateCarrierTracking(id, request), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<ShipmentResponse>> advanceStatus(
            @PathVariable UUID id,
            @Valid @RequestBody AdvanceStatusRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(shipmentService.advanceStatus(id, request), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/inbound-deliveries")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<InboundReceiptResponse>> confirmInboundDelivery(
            @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody InboundDeliveryRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        String bearerToken = String.valueOf(authentication.getCredentials());
        return ResponseEntity.ok(ApiResponse.ok(
                shipmentService.confirmInboundDelivery(id, idempotencyKey, request, bearerToken),
                httpRequest.getRequestURI()
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER', 'SUPPORT', 'CUSTOMER')")
    public ResponseEntity<ApiResponse<ShipmentResponse>> getById(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID requesterId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(
                shipmentService.getById(id, requesterId, isCustomerOnly(authentication)),
                httpRequest.getRequestURI()
        ));
    }

    @GetMapping("/tracking/{trackingNumber}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER', 'SUPPORT', 'CUSTOMER')")
    public ResponseEntity<ApiResponse<ShipmentResponse>> getByTracking(
            @PathVariable String trackingNumber,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID requesterId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(
                shipmentService.getByTrackingNumber(trackingNumber, requesterId, isCustomerOnly(authentication)),
                httpRequest.getRequestURI()
        ));
    }

    @GetMapping("/order/{orderId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'SUPPORT', 'CUSTOMER')")
    public ResponseEntity<ApiResponse<List<ShipmentResponse>>> getByOrderId(
            @PathVariable UUID orderId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID requesterId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(
                shipmentService.getByOrderId(orderId, requesterId, isCustomerOnly(authentication)),
                httpRequest.getRequestURI()
        ));
    }

    @GetMapping("/purchase-order/{purchaseOrderId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER', 'SUPPORT')")
    public ResponseEntity<ApiResponse<List<ShipmentResponse>>> getByPurchaseOrderId(
            @PathVariable UUID purchaseOrderId,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                shipmentService.getByPurchaseOrderId(purchaseOrderId),
                httpRequest.getRequestURI()
        ));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER', 'SUPPORT', 'CUSTOMER')")
    public ResponseEntity<ApiResponse<PageResponse<ShipmentResponse>>> list(
            @RequestParam(required = false) ShipmentStatus status,
            @RequestParam(required = false) ShipmentType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID requesterId = UUID.fromString(authentication.getName());
        Sort sort = com.scaleflow.common.web.SortValidator.buildSort(
                sortBy, sortDir,
                java.util.Set.of("createdAt", "updatedAt", "shipmentNumber", "status", "estimatedDeliveryDate"),
                "createdAt"
        );
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);
        return ResponseEntity.ok(ApiResponse.ok(
                shipmentService.list(status, type, requesterId, isCustomerOnly(authentication), pageable),
                httpRequest.getRequestURI()
        ));
    }

    private boolean isCustomerOnly(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CUSTOMER".equals(a.getAuthority()));
    }
}
