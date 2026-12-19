package com.scaleflow.notification.repository;

import com.scaleflow.notification.domain.Notification;
import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.domain.NotificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID>, JpaSpecificationExecutor<Notification> {

    Optional<Notification> findByRecipientIdAndChannelAndIdempotencyKey(
            UUID recipientId, NotificationChannel channel, String idempotencyKey
    );

    long countByRecipientIdAndStatusNot(UUID recipientId, NotificationStatus status);

    @Modifying
    @Query("UPDATE Notification n SET n.status = :readStatus, n.readAt = :now, n.updatedAt = :now " +
           "WHERE n.recipientId = :recipientId AND n.status = :sentStatus")
    int markAllSentAsReadForRecipient(
            @Param("recipientId") UUID recipientId,
            @Param("sentStatus") NotificationStatus sentStatus,
            @Param("readStatus") NotificationStatus readStatus,
            @Param("now") Instant now
    );
}
