package com.scaleflow.notification.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.notification.dto.NotificationDtos.*;
import com.scaleflow.notification.service.NotificationTemplateService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/templates")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
public class NotificationTemplateController {

    private final NotificationTemplateService templateService;

    public NotificationTemplateController(NotificationTemplateService templateService) {
        this.templateService = templateService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TemplateResponse>> create(
            @Valid @RequestBody CreateTemplateRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(templateService.create(request), httpRequest.getRequestURI()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<TemplateResponse>> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTemplateRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(templateService.update(id, request), httpRequest.getRequestURI()));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TemplateResponse>>> listAll(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(templateService.listAll(), httpRequest.getRequestURI()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TemplateResponse>> getById(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(templateService.getById(id), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<ApiResponse<TemplateResponse>> activate(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(templateService.setActive(id, true), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<ApiResponse<TemplateResponse>> deactivate(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(templateService.setActive(id, false), httpRequest.getRequestURI()));
    }

    @PostMapping("/{id}/preview")
    public ResponseEntity<ApiResponse<RenderedTemplateResponse>> preview(
            @PathVariable UUID id,
            @Valid @RequestBody PreviewTemplateRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(templateService.preview(id, request.variables()), httpRequest.getRequestURI()));
    }
}
