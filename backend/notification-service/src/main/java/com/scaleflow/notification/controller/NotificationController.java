package com.scaleflow.notification.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.notification.domain.NotificationStatus;
import com.scaleflow.notification.dto.NotificationDtos.*;
import com.scaleflow.notification.events.NotificationEventConsumer;
import com.scaleflow.notification.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationEventConsumer eventConsumer;

    public NotificationController(
            NotificationService notificationService,
            NotificationEventConsumer eventConsumer
    ) {
        this.notificationService = notificationService;
        this.eventConsumer = eventConsumer;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> getMyNotifications(
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID recipientId = UUID.fromString(authentication.getName());
        Sort sort = com.scaleflow.common.web.SortValidator.buildSort(
                sortBy, sortDir,
                java.util.Set.of("createdAt", "updatedAt", "status", "sentAt", "readAt"),
                "createdAt"
        );
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.getForRecipient(recipientId, unreadOnly, status, pageable),
                httpRequest.getRequestURI()
        ));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount(
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID recipientId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.getUnreadCount(recipientId),
                httpRequest.getRequestURI()
        ));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID recipientId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.markAsRead(id, recipientId),
                httpRequest.getRequestURI()
        ));
    }

    @PostMapping("/read-all")
    public ResponseEntity<ApiResponse<MarkAllReadResponse>> markAllAsRead(
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        UUID recipientId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.markAllAsRead(recipientId),
                httpRequest.getRequestURI()
        ));
    }

    @PostMapping("/internal/dispatch")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<NotificationResponse>> dispatchInternal(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateNotificationRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(notificationService.createAndDispatch(idempotencyKey, request), httpRequest.getRequestURI()));
    }

    @PostMapping("/internal/events")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<NotificationResponse>> processEvent(
            @Valid @RequestBody NotificationEventRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(eventConsumer.handleEvent(request), httpRequest.getRequestURI()));
    }

    @PostMapping("/internal/{id}/retry")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    public ResponseEntity<ApiResponse<NotificationResponse>> retryFailed(
            @PathVariable UUID id,
            @RequestParam(required = false) EmailSimulationMode simulationMode,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.retryFailed(id, simulationMode),
                httpRequest.getRequestURI()
        ));
    }
}
