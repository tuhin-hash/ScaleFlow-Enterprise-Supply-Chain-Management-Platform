package com.scaleflow.supplier.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.supplier.domain.PurchaseOrderStatus;
import com.scaleflow.supplier.dto.SupplierDtos.*;
import com.scaleflow.supplier.service.PurchaseOrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/purchase-orders")
public class PurchaseOrderController {

    private final PurchaseOrderService poService;

    public PurchaseOrderController(PurchaseOrderService poService) {
        this.poService = poService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> create(
            @Valid @RequestBody CreatePurchaseOrderRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(poService.create(request), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/items")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> addItem(
            @PathVariable UUID id,
            @Valid @RequestBody PurchaseOrderItemInput request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(poService.addItem(id, request), httpRequest.getRequestURI()));
    }

    @PutMapping("/{id}/items/{itemId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> updateDraftItem(
            @PathVariable UUID id,
            @PathVariable UUID itemId,
            @RequestParam int quantityOrdered,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(poService.updateDraftItemQuantity(id, itemId, quantityOrdered), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> submit(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(poService.submit(id), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/acknowledge")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> acknowledge(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) StatusReasonRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(poService.acknowledge(id, request != null ? request.reason() : null), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> receive(
            @PathVariable UUID id,
            @Valid @RequestBody ReceiveItemsRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(poService.receiveItems(id, request), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> cancel(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) StatusReasonRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(poService.cancel(id, request != null ? request.reason() : null), httpRequest.getRequestURI()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> getById(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(poService.getById(id), httpRequest.getRequestURI()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<PageResponse<PurchaseOrderResponse>>> list(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            HttpServletRequest httpRequest
    ) {
        Sort sort = com.scaleflow.common.web.SortValidator.buildSort(
                sortBy, sortDir,
                java.util.Set.of("createdAt", "updatedAt", "purchaseOrderNumber", "status", "orderDate", "totalAmount"),
                "createdAt"
        );
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);
        return ResponseEntity.ok(ApiResponse.ok(poService.list(supplierId, status, pageable), httpRequest.getRequestURI()));
    }
}
