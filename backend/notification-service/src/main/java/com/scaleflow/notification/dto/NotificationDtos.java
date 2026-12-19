package com.scaleflow.notification.dto;

import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.domain.NotificationStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public enum EmailSimulationMode {
        SUCCESS,
        FAILURE
    }

    public record CreateNotificationRequest(
            @NotNull UUID recipientId,
            @Email @Size(max = 255) String recipientEmail,
            @NotBlank @Size(max = 64) String notificationType,
            @NotNull NotificationChannel channel,
            String templateCode,
            Map<String, String> templateVariables,
            @Size(max = 255) String title,
            @Size(max = 4000) String message,
            @Size(max = 64) String referenceType,
            UUID referenceId,
            @Min(0) @Max(10) Integer maxRetries,
            EmailSimulationMode simulationMode
    ) {
    }

    public record NotificationResponse(
            UUID id,
            UUID recipientId,
            String recipientEmail,
            String notificationType,
            NotificationChannel channel,
            UUID templateId,
            String title,
            String message,
            NotificationStatus status,
            String referenceType,
            UUID referenceId,
            String idempotencyKey,
            int retryCount,
            int maxRetries,
            String lastError,
            Instant createdAt,
            Instant sentAt,
            Instant readAt
    ) {
    }

    public record UnreadCountResponse(long unreadCount) {
    }

    public record MarkAllReadResponse(int updatedCount) {
    }

    public record CreateTemplateRequest(
            @NotBlank @Size(max = 64) String templateCode,
            @NotBlank @Size(max = 150) String name,
            @NotNull NotificationChannel channel,
            @NotBlank @Size(max = 255) String subjectTemplate,
            @NotBlank @Size(max = 4000) String bodyTemplate
    ) {
    }

    public record UpdateTemplateRequest(
            @NotBlank @Size(max = 150) String name,
            @NotNull NotificationChannel channel,
            @NotBlank @Size(max = 255) String subjectTemplate,
            @NotBlank @Size(max = 4000) String bodyTemplate
    ) {
    }

    public record PreviewTemplateRequest(
            @NotNull Map<String, String> variables
    ) {
    }

    public record RenderedTemplateResponse(
            String templateCode,
            NotificationChannel channel,
            String subject,
            String body
    ) {
    }

    public record TemplateResponse(
            UUID id,
            String templateCode,
            String name,
            NotificationChannel channel,
            String subjectTemplate,
            String bodyTemplate,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record NotificationEventRequest(
            @NotNull UUID eventId,
            @NotBlank @Size(max = 64) String eventType,
            @NotNull UUID recipientId,
            @Email @Size(max = 255) String recipientEmail,
            NotificationChannel channel,
            Map<String, Object> payload,
            EmailSimulationMode simulationMode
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
