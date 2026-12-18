package com.scaleflow.inventory.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.inventory.dto.InventoryDtos.*;
import com.scaleflow.inventory.service.InventoryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ApiResponse<ProductInventorySummaryResponse>> getProductInventory(
            @PathVariable UUID productId,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.getProductInventory(productId), httpRequest.getRequestURI()));
    }

    @PostMapping("/adjust")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> adjustStock(
            @Valid @RequestBody StockAdjustmentRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.adjustStock(request), httpRequest.getRequestURI()));
    }

    @PostMapping("/reservations")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'CUSTOMER')")
    public ResponseEntity<ApiResponse<ReservationResponse>> reserveStock(
            @Valid @RequestBody ReserveStockRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(inventoryService.reserveStock(request), httpRequest.getRequestURI()));
    }

    @PostMapping("/reservations/{reservationId}/release")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'CUSTOMER')")
    public ResponseEntity<ApiResponse<ReservationResponse>> releaseReservation(
            @PathVariable UUID reservationId,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.releaseReservation(reservationId), httpRequest.getRequestURI()));
    }
}
