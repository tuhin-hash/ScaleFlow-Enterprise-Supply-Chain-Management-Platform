package com.scaleflow.notification.service;

import com.scaleflow.notification.domain.Notification;
import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.domain.NotificationStatus;
import com.scaleflow.notification.dto.NotificationDtos.*;
import com.scaleflow.notification.events.DomainNotificationEventHandler;
import com.scaleflow.notification.exception.ForbiddenNotificationAccessException;
import com.scaleflow.notification.exception.InvalidNotificationStateException;
import com.scaleflow.notification.provider.EmailProvider;
import com.scaleflow.notification.provider.SimulatedEmailProvider;
import com.scaleflow.notification.repository.NotificationRepository;
import com.scaleflow.notification.repository.ProcessedNotificationEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private NotificationTxHelper txHelper;
    @Mock private NotificationTemplateService templateService;
    @Mock private ProcessedNotificationEventRepository processedEventRepository;

    private NotificationService createService(EmailProvider emailProvider) {
        return new NotificationService(notificationRepository, txHelper, templateService, emailProvider);
    }

    @Test
    void idempotencyReplayReturnsExistingNotificationWithoutCreatingDuplicate() {
        NotificationService service = createService(new SimulatedEmailProvider());
        UUID recipientId = UUID.randomUUID();
        Notification existing = new Notification(
                UUID.randomUUID(), recipientId, null, "ORDER_CONFIRMED", NotificationChannel.IN_APP,
                null, "Title", "Message", "ORDER", UUID.randomUUID(), "key-1", 3
        );
        existing.markProcessing();
        existing.markSent();
        NotificationResponse expected = sampleResponse(existing);

        when(txHelper.findByIdempotencyKey(recipientId, NotificationChannel.IN_APP, "key-1"))
                .thenReturn(Optional.of(existing));
        when(txHelper.toResponse(existing)).thenReturn(expected);

        NotificationResponse actual = service.createAndDispatch("key-1", new CreateNotificationRequest(
                recipientId, null, "ORDER_CONFIRMED", NotificationChannel.IN_APP,
                null, null, "Title", "Message", "ORDER", existing.getReferenceId(), 3, null
        ));

        assertThat(actual.id()).isEqualTo(existing.getId());
        verify(txHelper, never()).createAsProcessing(any());
    }

    @Test
    void simulatedEmailFailureAndRetryLimitEnforcement() {
        NotificationService service = createService(new SimulatedEmailProvider());
        UUID recipientId = UUID.randomUUID();
        Notification emailNotif = new Notification(
                UUID.randomUUID(), recipientId, "user@example.com", "PAYMENT_FAILED", NotificationChannel.EMAIL,
                null, "Payment Failed", "Please retry", "PAYMENT", UUID.randomUUID(), "key-fail", 1
        );

        when(txHelper.findByIdempotencyKey(recipientId, NotificationChannel.EMAIL, "key-fail"))
                .thenReturn(Optional.empty());
        when(txHelper.createAsProcessing(any())).thenReturn(emailNotif);
        when(txHelper.markFailed(eq(emailNotif.getId()), any())).thenAnswer(inv -> {
            emailNotif.markFailed(inv.getArgument(1));
            return emailNotif;
        });
        when(txHelper.toResponse(emailNotif)).thenAnswer(inv -> sampleResponse(emailNotif));

        NotificationResponse failed = service.createAndDispatch("key-fail", new CreateNotificationRequest(
                recipientId, "user@example.com", "PAYMENT_FAILED", NotificationChannel.EMAIL,
                null, null, "Payment Failed", "Please retry", "PAYMENT", emailNotif.getReferenceId(),
                1, EmailSimulationMode.FAILURE
        ));
        assertThat(failed.status()).isEqualTo(NotificationStatus.FAILED);
        assertThat(failed.retryCount()).isEqualTo(1);

        // Retry limit is 1 and retryCount is already 1 -> prepareForRetry throws InvalidNotificationStateException
        when(txHelper.prepareForRetry(emailNotif.getId())).thenThrow(
                new InvalidNotificationStateException("Notification cannot be retried")
        );
        assertThatThrownBy(() -> service.retryFailed(emailNotif.getId(), EmailSimulationMode.SUCCESS))
                .isInstanceOf(InvalidNotificationStateException.class)
                .hasMessageContaining("cannot be retried");
    }

    @Test
    void ownershipCheckPreventsReadingAnotherUsersNotification() {
        NotificationService service = createService(new SimulatedEmailProvider());
        UUID owner = UUID.randomUUID();
        UUID attacker = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();
        Notification notif = new Notification(
                notifId, owner, null, "SYSTEM", NotificationChannel.IN_APP,
                null, "T", "M", null, null, "k-own", 3
        );
        when(notificationRepository.findById(notifId)).thenReturn(Optional.of(notif));

        assertThatThrownBy(() -> service.markAsRead(notifId, attacker))
                .isInstanceOf(ForbiddenNotificationAccessException.class);
    }

    @Test
    void eventHandlerDeduplicatesDuplicateEventIdsAndRejectsUnsupportedTypes() {
        NotificationService mockNotificationService = mock(NotificationService.class);
        DomainNotificationEventHandler handler = new DomainNotificationEventHandler(
                processedEventRepository, mockNotificationService
        );

        UUID eventId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID existingNotifId = UUID.randomUUID();

        when(processedEventRepository.existsById(eventId)).thenReturn(true);
        Notification existing = new Notification(
                existingNotifId, recipientId, null, "ORDER_CONFIRMED", NotificationChannel.IN_APP,
                null, "Order Confirmed", "Done", "ORDER", UUID.randomUUID(), "evt:" + eventId, 3
        );
        when(mockNotificationService.createAndDispatch(eq("evt:" + eventId), any()))
                .thenReturn(sampleResponse(existing));

        NotificationResponse deduped = handler.handleEvent(new NotificationEventRequest(
                eventId, "order.confirmed", recipientId, null, NotificationChannel.IN_APP, Map.of("orderNumber", "ORD-1"), null
        ));
        assertThat(deduped.id()).isEqualTo(existingNotifId);
        verify(processedEventRepository, never()).save(any());

        assertThatThrownBy(() -> handler.handleEvent(new NotificationEventRequest(
                UUID.randomUUID(), "unsupported.event", recipientId, null, NotificationChannel.IN_APP, Map.of(), null
        ))).isInstanceOf(InvalidNotificationStateException.class)
                .hasMessageContaining("Unsupported notification eventType");
    }

    private NotificationResponse sampleResponse(Notification n) {
        return new NotificationResponse(
                n.getId(), n.getRecipientId(), n.getRecipientEmail(), n.getNotificationType(), n.getChannel(),
                n.getTemplateId(), n.getTitle(), n.getMessage(), n.getStatus(), n.getReferenceType(),
                n.getReferenceId(), n.getIdempotencyKey(), n.getRetryCount(), n.getMaxRetries(),
                n.getLastError(), Instant.now(), n.getSentAt(), n.getReadAt()
        );
    }
}
