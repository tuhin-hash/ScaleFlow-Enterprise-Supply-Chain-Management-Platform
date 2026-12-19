package com.scaleflow.notification.service;

import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.notification.domain.Notification;
import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.domain.NotificationStatus;
import com.scaleflow.notification.dto.NotificationDtos.NotificationResponse;
import com.scaleflow.notification.exception.InvalidNotificationStateException;
import com.scaleflow.notification.repository.NotificationRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Component
public class NotificationTxHelper {

    private final NotificationRepository notificationRepository;

    public NotificationTxHelper(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public Optional<Notification> findByIdempotencyKey(UUID recipientId, NotificationChannel channel, String idempotencyKey) {
        return notificationRepository.findByRecipientIdAndChannelAndIdempotencyKey(recipientId, channel, idempotencyKey);
    }

    @Transactional
    public Notification createAsProcessing(Notification notification) {
        notification.markProcessing();
        return notificationRepository.saveAndFlush(notification);
    }

    @Transactional
    public Notification prepareForRetry(UUID notificationId) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        if (!n.canRetry()) {
            throw new InvalidNotificationStateException(
                    "Notification cannot be retried (status=" + n.getStatus()
                            + ", retryCount=" + n.getRetryCount() + ", maxRetries=" + n.getMaxRetries() + ")"
            );
        }
        n.markProcessing();
        return notificationRepository.saveAndFlush(n);
    }

    @Transactional
    public Notification markSent(UUID notificationId) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        n.markSent();
        return notificationRepository.saveAndFlush(n);
    }

    @Transactional
    public Notification markFailed(UUID notificationId, String sanitizedError) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        n.markFailed(sanitizedError);
        return notificationRepository.saveAndFlush(n);
    }

    public NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
                n.getId(), n.getRecipientId(), n.getRecipientEmail(), n.getNotificationType(),
                n.getChannel(), n.getTemplateId(), n.getTitle(), n.getMessage(),
                n.getStatus(), n.getReferenceType(), n.getReferenceId(), n.getIdempotencyKey(),
                n.getRetryCount(), n.getMaxRetries(), n.getLastError(),
                n.getCreatedAt(), n.getSentAt(), n.getReadAt()
        );
    }
}
