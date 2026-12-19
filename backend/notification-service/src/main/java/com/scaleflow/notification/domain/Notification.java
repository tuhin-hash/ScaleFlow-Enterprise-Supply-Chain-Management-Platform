package com.scaleflow.notification.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "notifications",
        uniqueConstraints = @UniqueConstraint(name = "uk_notifications_recipient_idem", columnNames = {"recipient_id", "channel", "idempotency_key"})
)
public class Notification {

    @Id
    private UUID id;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Column(name = "recipient_email", length = 255)
    private String recipientEmail;

    @Column(name = "notification_type", nullable = false, length = 64)
    private String notificationType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private NotificationChannel channel;

    @Column(name = "template_id")
    private UUID templateId;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private NotificationStatus status;

    @Column(name = "reference_type", length = 64)
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "max_retries", nullable = false)
    private int maxRetries;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "read_at")
    private Instant readAt;

    protected Notification() {
    }

    public Notification(
            UUID id, UUID recipientId, String recipientEmail, String notificationType,
            NotificationChannel channel, UUID templateId, String title, String message,
            String referenceType, UUID referenceId, String idempotencyKey, int maxRetries
    ) {
        this.id = id;
        this.recipientId = recipientId;
        this.recipientEmail = recipientEmail;
        this.notificationType = notificationType;
        this.channel = channel;
        this.templateId = templateId;
        this.title = title;
        this.message = message;
        this.status = NotificationStatus.PENDING;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.idempotencyKey = idempotencyKey;
        this.retryCount = 0;
        this.maxRetries = maxRetries;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markProcessing() {
        transitionTo(NotificationStatus.PROCESSING);
    }

    public void markSent() {
        transitionTo(NotificationStatus.SENT);
        this.sentAt = Instant.now();
        this.lastError = null;
    }

    public void markFailed(String sanitizedError) {
        transitionTo(NotificationStatus.FAILED);
        this.retryCount++;
        this.lastError = sanitizedError != null && sanitizedError.length() > 500
                ? sanitizedError.substring(0, 500)
                : sanitizedError;
    }

    public void markRead() {
        if (this.status == NotificationStatus.READ) {
            return;
        }
        transitionTo(NotificationStatus.READ);
        this.readAt = Instant.now();
    }

    public boolean canRetry() {
        return this.status == NotificationStatus.FAILED && this.retryCount < this.maxRetries;
    }

    private void transitionTo(NotificationStatus next) {
        if (!this.status.canTransitionTo(next)) {
            throw new IllegalStateException("Invalid notification transition from " + this.status + " to " + next);
        }
        this.status = next;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getRecipientId() { return recipientId; }
    public String getRecipientEmail() { return recipientEmail; }
    public String getNotificationType() { return notificationType; }
    public NotificationChannel getChannel() { return channel; }
    public UUID getTemplateId() { return templateId; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public NotificationStatus getStatus() { return status; }
    public String getReferenceType() { return referenceType; }
    public UUID getReferenceId() { return referenceId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public int getRetryCount() { return retryCount; }
    public int getMaxRetries() { return maxRetries; }
    public String getLastError() { return lastError; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getSentAt() { return sentAt; }
    public Instant getReadAt() { return readAt; }
}
