package com.scaleflow.common.outbox;

import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Short isolated transactions for outbox claim and completion so no DB transaction stays open during Kafka I/O.
 */
public class OutboxTxHelper {

    private final OutboxEventRepository outboxRepository;

    public OutboxTxHelper(OutboxEventRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Transactional(readOnly = true)
    public List<UUID> findDispatchableIds(Instant now, Instant staleBefore, int batchSize) {
        return outboxRepository.findDispatchableIds(now, staleBefore, PageRequest.of(0, Math.max(1, batchSize)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<OutboxEvent> tryClaim(UUID id, Instant now, Instant staleBefore, String instanceId) {
        int updated = outboxRepository.claimForProcessing(id, now, staleBefore, instanceId);
        if (updated != 1) {
            return Optional.empty();
        }
        return outboxRepository.findById(id);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markPublished(UUID id, Instant publishedAt) {
        outboxRepository.markPublished(id, publishedAt);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(UUID id, int retryCount, Instant nextAttemptAt, String sanitizedError) {
        outboxRepository.markFailed(id, retryCount, nextAttemptAt, sanitizedError);
    }
}
