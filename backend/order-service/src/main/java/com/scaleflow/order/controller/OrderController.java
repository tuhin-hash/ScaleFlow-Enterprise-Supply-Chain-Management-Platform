package com.scaleflow.order.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.order.domain.OrderStatus;
import com.scaleflow.order.dto.OrderDtos.*;
import com.scaleflow.order.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID userId = UUID.fromString(authentication.getName());
        String bearerToken = String.valueOf(authentication.getCredentials());
        OrderService.OrderCreationResult result = orderService.createOrderWithResult(userId, idempotencyKey, request, bearerToken);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status)
                .body(ApiResponse.ok(result.order(), httpRequest.getRequestURI()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> getById(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID userId = UUID.fromString(authentication.getName());
        boolean isAdmin = isAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.ok(orderService.getById(id, userId, isAdmin), httpRequest.getRequestURI()));
    }

    @GetMapping("/number/{orderNumber}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> getByOrderNumber(
            @PathVariable String orderNumber,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID userId = UUID.fromString(authentication.getName());
        boolean isAdmin = isAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.ok(orderService.getByOrderNumber(orderNumber, userId, isAdmin), httpRequest.getRequestURI()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<OrderResponse>>> listOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID userId = UUID.fromString(authentication.getName());
        boolean isAdmin = isAdmin(authentication);
        Sort sort = com.scaleflow.common.web.SortValidator.buildSort(
                sortBy, sortDir,
                java.util.Set.of("createdAt", "updatedAt", "orderNumber", "totalAmount", "status"),
                "createdAt"
        );
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);

        return ResponseEntity.ok(ApiResponse.ok(
                orderService.listOrders(userId, isAdmin, status, fromDate, toDate, pageable),
                httpRequest.getRequestURI()
        ));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> cancelOrder(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelOrderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID userId = UUID.fromString(authentication.getName());
        boolean isAdmin = isAdmin(authentication);
        String bearerToken = String.valueOf(authentication.getCredentials());
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                orderService.cancelOrder(id, userId, isAdmin, reason, bearerToken),
                httpRequest.getRequestURI()
        ));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
