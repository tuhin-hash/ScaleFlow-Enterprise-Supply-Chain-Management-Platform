package com.scaleflow.supplier.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.supplier.domain.SupplierStatus;
import com.scaleflow.supplier.dto.SupplierDtos.*;
import com.scaleflow.supplier.service.SupplierService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierController {

    private final SupplierService supplierService;

    public SupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierResponse>> register(
            @Valid @RequestBody CreateSupplierRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(supplierService.register(request), httpRequest.getRequestURI()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierResponse>> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSupplierRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.update(id, request), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierResponse>> activate(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.setStatus(id, SupplierStatus.ACTIVE), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierResponse>> deactivate(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.setStatus(id, SupplierStatus.INACTIVE), httpRequest.getRequestURI()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<SupplierResponse>> getById(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.getById(id), httpRequest.getRequestURI()));
    }

    @GetMapping("/code/{supplierCode}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<SupplierResponse>> getByCode(@PathVariable String supplierCode, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.getByCode(supplierCode), httpRequest.getRequestURI()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<PageResponse<SupplierResponse>>> search(
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) SupplierStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            HttpServletRequest httpRequest
    ) {
        Sort sort = com.scaleflow.common.web.SortValidator.buildSort(
                sortBy, sortDir,
                java.util.Set.of("createdAt", "updatedAt", "supplierCode", "companyName", "city", "status"),
                "createdAt"
        );
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);
        return ResponseEntity.ok(ApiResponse.ok(supplierService.search(companyName, city, status, pageable), httpRequest.getRequestURI()));
    }

    @PostMapping("/{supplierId}/products")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierProductResponse>> addProduct(
            @PathVariable UUID supplierId,
            @Valid @RequestBody AddSupplierProductRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(supplierService.addProduct(supplierId, request), httpRequest.getRequestURI()));
    }

    @PutMapping("/{supplierId}/products/{supplierProductId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierProductResponse>> updateProduct(
            @PathVariable UUID supplierId,
            @PathVariable UUID supplierProductId,
            @Valid @RequestBody UpdateSupplierProductRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.updateProduct(supplierId, supplierProductId, request), httpRequest.getRequestURI()));
    }

    @GetMapping("/{supplierId}/products")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<List<SupplierProductResponse>>> getCatalogue(
            @PathVariable UUID supplierId,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.getCatalogue(supplierId), httpRequest.getRequestURI()));
    }

    @GetMapping("/products/{productId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<List<SupplierProductResponse>>> findSuppliersForProduct(
            @PathVariable UUID productId,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.findSuppliersForProduct(productId), httpRequest.getRequestURI()));
    }
}
