package com.scaleflow.common.outbox;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    Optional<OutboxEvent> findByEventId(UUID eventId);

    @Query("""
            SELECT o.id FROM OutboxEvent o
            WHERE (o.status = com.scaleflow.common.outbox.OutboxStatus.PENDING AND o.nextAttemptAt <= :now)
               OR (o.status = com.scaleflow.common.outbox.OutboxStatus.FAILED AND o.retryCount < o.maxRetries AND o.nextAttemptAt <= :now)
               OR (o.status = com.scaleflow.common.outbox.OutboxStatus.PROCESSING AND o.lockedAt < :staleBefore)
            ORDER BY o.createdAt ASC
            """)
    List<UUID> findDispatchableIds(
            @Param("now") Instant now,
            @Param("staleBefore") Instant staleBefore,
            Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE OutboxEvent o
            SET o.status = com.scaleflow.common.outbox.OutboxStatus.PROCESSING,
                o.lockedAt = :now,
                o.lockedBy = :lockedBy
            WHERE o.id = :id
              AND (
                    (o.status = com.scaleflow.common.outbox.OutboxStatus.PENDING AND o.nextAttemptAt <= :now)
                 OR (o.status = com.scaleflow.common.outbox.OutboxStatus.FAILED AND o.retryCount < o.maxRetries AND o.nextAttemptAt <= :now)
                 OR (o.status = com.scaleflow.common.outbox.OutboxStatus.PROCESSING AND o.lockedAt < :staleBefore)
              )
            """)
    int claimForProcessing(
            @Param("id") UUID id,
            @Param("now") Instant now,
            @Param("staleBefore") Instant staleBefore,
            @Param("lockedBy") String lockedBy
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE OutboxEvent o
            SET o.status = com.scaleflow.common.outbox.OutboxStatus.PUBLISHED,
                o.publishedAt = :publishedAt,
                o.lockedAt = null,
                o.lockedBy = null,
                o.lastError = null
            WHERE o.id = :id
              AND o.status = com.scaleflow.common.outbox.OutboxStatus.PROCESSING
            """)
    int markPublished(@Param("id") UUID id, @Param("publishedAt") Instant publishedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE OutboxEvent o
            SET o.status = com.scaleflow.common.outbox.OutboxStatus.FAILED,
                o.retryCount = :retryCount,
                o.nextAttemptAt = :nextAttemptAt,
                o.lockedAt = null,
                o.lockedBy = null,
                o.lastError = :lastError
            WHERE o.id = :id
              AND o.status = com.scaleflow.common.outbox.OutboxStatus.PROCESSING
            """)
    int markFailed(
            @Param("id") UUID id,
            @Param("retryCount") int retryCount,
            @Param("nextAttemptAt") Instant nextAttemptAt,
            @Param("lastError") String lastError
    );

    long countByStatus(OutboxStatus status);
}
