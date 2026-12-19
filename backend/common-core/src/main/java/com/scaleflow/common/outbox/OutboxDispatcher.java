package com.scaleflow.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Reliable at-least-once outbox dispatcher with atomic claim, stuck-PROCESSING recovery,
 * bounded exponential backoff, and sanitized error recording.
 */
public class OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(?i)(password|secret|token|authorization|bearer)[=:\\s]+[^\\s,;]+"
    );

    private final OutboxTxHelper txHelper;
    private final OutboxPublisher publisher;
    private final String instanceId;
    private final int batchSize;
    private final long staleProcessingMs;
    private final long baseBackoffMs;
    private final long maxBackoffMs;

    public OutboxDispatcher(
            OutboxTxHelper txHelper,
            OutboxPublisher publisher,
            String instanceId,
            int batchSize,
            long staleProcessingMs,
            long baseBackoffMs,
            long maxBackoffMs
    ) {
        this.txHelper = txHelper;
        this.publisher = publisher;
        this.instanceId = instanceId;
        this.batchSize = batchSize;
        this.staleProcessingMs = staleProcessingMs;
        this.baseBackoffMs = baseBackoffMs;
        this.maxBackoffMs = maxBackoffMs;
    }

    @Scheduled(fixedDelayString = "${scaleflow.outbox.poll-interval-ms:2000}")
    public void scheduledDispatch() {
        dispatchPendingBatch();
    }

    public int dispatchPendingBatch() {
        Instant now = Instant.now();
        Instant staleBefore = now.minusMillis(staleProcessingMs);
        List<UUID> candidateIds = txHelper.findDispatchableIds(now, staleBefore, batchSize);
        int publishedCount = 0;

        for (UUID id : candidateIds) {
            Optional<OutboxEvent> claimedOpt = txHelper.tryClaim(id, now, staleBefore, instanceId);
            if (claimedOpt.isEmpty()) {
                continue;
            }
            OutboxEvent event = claimedOpt.get();
            try {
                publisher.publish(event);
                txHelper.markPublished(event.getId(), Instant.now());
                publishedCount++;
                log.debug("[OutboxDispatcher] Published eventId={} topic={} eventType={}",
                        event.getEventId(), event.getTopic(), event.getEventType());
            } catch (Exception ex) {
                int nextRetryCount = event.getRetryCount() + 1;
                long backoffMs = computeBackoffMs(nextRetryCount);
                String sanitized = sanitizeError(ex.getMessage());
                txHelper.markFailed(
                        event.getId(),
                        nextRetryCount,
                        Instant.now().plusMillis(backoffMs),
                        sanitized
                );
                log.warn("[OutboxDispatcher] Failed eventId={} topic={} attempt={}/{} reason={}",
                        event.getEventId(), event.getTopic(), nextRetryCount, event.getMaxRetries(), sanitized);
            }
        }
        return publishedCount;
    }

    public long computeBackoffMs(int attempt) {
        int exp = Math.min(Math.max(attempt - 1, 0), 10);
        long delay = baseBackoffMs * (1L << exp);
        return Math.min(delay, maxBackoffMs);
    }

    public static String sanitizeError(String raw) {
        if (raw == null || raw.isBlank()) {
            return "Unknown dispatch error";
        }
        String singleLine = raw.replace('\r', ' ').replace('\n', ' ').trim();
        String redacted = SENSITIVE_PATTERN.matcher(singleLine).replaceAll("$1=[REDACTED]");
        return redacted.length() > 500 ? redacted.substring(0, 500) : redacted;
    }
}
