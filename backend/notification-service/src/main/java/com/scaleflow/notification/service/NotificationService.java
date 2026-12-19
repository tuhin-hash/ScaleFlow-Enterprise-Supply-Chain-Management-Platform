package com.scaleflow.notification.service;

import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.notification.domain.Notification;
import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.domain.NotificationStatus;
import com.scaleflow.notification.dto.NotificationDtos.*;
import com.scaleflow.notification.exception.ForbiddenNotificationAccessException;
import com.scaleflow.notification.exception.InvalidNotificationStateException;
import com.scaleflow.notification.exception.InvalidTemplateException;
import com.scaleflow.notification.provider.EmailProvider;
import com.scaleflow.notification.provider.EmailProvider.EmailDeliveryResult;
import com.scaleflow.notification.repository.NotificationRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class NotificationService {

    private static final int DEFAULT_MAX_RETRIES = 3;

    private final NotificationRepository notificationRepository;
    private final NotificationTxHelper txHelper;
    private final NotificationTemplateService templateService;
    private final EmailProvider emailProvider;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationTxHelper txHelper,
            NotificationTemplateService templateService,
            EmailProvider emailProvider
    ) {
        this.notificationRepository = notificationRepository;
        this.txHelper = txHelper;
        this.templateService = templateService;
        this.emailProvider = emailProvider;
    }

    public NotificationResponse createAndDispatch(String idempotencyKey, CreateNotificationRequest req) {
        String normalizedKey = idempotencyKey.trim();
        Optional<Notification> existing = txHelper.findByIdempotencyKey(req.recipientId(), req.channel(), normalizedKey);
        if (existing.isPresent()) {
            return txHelper.toResponse(existing.get());
        }

        UUID templateId = null;
        String resolvedTitle;
        String resolvedMessage;

        if (req.templateCode() != null && !req.templateCode().isBlank()) {
            RenderedTemplateResponse rendered = templateService.renderActiveByCode(req.templateCode(), req.templateVariables());
            if (rendered.channel() != req.channel()) {
                throw new InvalidTemplateException("Template channel " + rendered.channel() + " does not match " + req.channel());
            }
            templateId = templateService.resolveTemplateId(req.templateCode());
            resolvedTitle = rendered.subject();
            resolvedMessage = rendered.body();
        } else {
            if (req.title() == null || req.title().isBlank() || req.message() == null || req.message().isBlank()) {
                throw new InvalidTemplateException("title and message are required when templateCode is not provided");
            }
            resolvedTitle = req.title().trim();
            resolvedMessage = req.message().trim();
        }

        int maxRetries = req.maxRetries() != null ? req.maxRetries() : DEFAULT_MAX_RETRIES;
        Notification entity = new Notification(
                UUID.randomUUID(),
                req.recipientId(),
                req.recipientEmail() != null ? req.recipientEmail().trim().toLowerCase() : null,
                req.notificationType().trim().toUpperCase(),
                req.channel(),
                templateId,
                resolvedTitle,
                resolvedMessage,
                req.referenceType(),
                req.referenceId(),
                normalizedKey,
                maxRetries
        );

        Notification processing;
        try {
            processing = txHelper.createAsProcessing(entity);
        } catch (DataIntegrityViolationException ex) {
            Notification concurrent = txHelper.findByIdempotencyKey(req.recipientId(), req.channel(), normalizedKey)
                    .orElseThrow(() -> ex);
            return txHelper.toResponse(concurrent);
        }

        return deliver(processing, req.simulationMode());
    }

    public NotificationResponse retryFailed(UUID notificationId, EmailSimulationMode simulationMode) {
        Notification processing = txHelper.prepareForRetry(notificationId);
        return deliver(processing, simulationMode);
    }

    private NotificationResponse deliver(Notification processing, EmailSimulationMode simulationMode) {
        if (processing.getChannel() == NotificationChannel.IN_APP) {
            return txHelper.toResponse(txHelper.markSent(processing.getId()));
        }

        EmailDeliveryResult result = emailProvider.send(
                processing.getRecipientEmail(),
                processing.getTitle(),
                processing.getMessage(),
                simulationMode
        );
        if (result.succeeded()) {
            return txHelper.toResponse(txHelper.markSent(processing.getId()));
        }
        return txHelper.toResponse(txHelper.markFailed(processing.getId(), result.sanitizedError()));
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getForRecipient(
            UUID recipientId,
            Boolean unreadOnly,
            NotificationStatus status,
            Pageable pageable
    ) {
        Specification<Notification> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("recipientId"), recipientId));
            if (Boolean.TRUE.equals(unreadOnly)) {
                predicates.add(cb.notEqual(root.get("status"), NotificationStatus.READ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<NotificationResponse> page = notificationRepository.findAll(spec, pageable).map(txHelper::toResponse);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(UUID recipientId) {
        return new UnreadCountResponse(notificationRepository.countByRecipientIdAndStatusNot(recipientId, NotificationStatus.READ));
    }

    @Transactional
    public NotificationResponse markAsRead(UUID notificationId, UUID recipientId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        if (!notification.getRecipientId().equals(recipientId)) {
            throw new ForbiddenNotificationAccessException("You do not have permission to access this notification");
        }
        if (notification.getStatus() != NotificationStatus.SENT && notification.getStatus() != NotificationStatus.READ) {
            throw new InvalidNotificationStateException("Cannot mark notification as READ from status " + notification.getStatus());
        }
        notification.markRead();
        notificationRepository.saveAndFlush(notification);
        return txHelper.toResponse(notification);
    }

    @Transactional
    public MarkAllReadResponse markAllAsRead(UUID recipientId) {
        int updated = notificationRepository.markAllSentAsReadForRecipient(
                recipientId, NotificationStatus.SENT, NotificationStatus.READ, Instant.now()
        );
        return new MarkAllReadResponse(updated);
    }
}
