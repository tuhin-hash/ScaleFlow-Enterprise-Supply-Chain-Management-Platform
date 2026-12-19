package com.scaleflow.common.outbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxDispatcherUnitTest {

    @Mock private OutboxTxHelper txHelper;
    @Mock private OutboxPublisher publisher;

    @Test
    void sanitizeErrorRedactsSecretsAndStripsNewlines() {
        String raw = "Failed auth\npassword=superSecret123 Bearer eyJhbGciOiJIUzI1NiJ9.abc\r\ntoken=xyz";
        String sanitized = OutboxDispatcher.sanitizeError(raw);
        assertThat(sanitized).doesNotContain("superSecret123");
        assertThat(sanitized).doesNotContain("eyJhbGciOiJIUzI1NiJ9");
        assertThat(sanitized).doesNotContain("xyz");
        assertThat(sanitized).doesNotContain("\n").doesNotContain("\r");
        assertThat(sanitized).contains("[REDACTED]");
    }

    @Test
    void computeBackoffUsesExponentialCap() {
        OutboxDispatcher dispatcher = new OutboxDispatcher(txHelper, publisher, "node-1", 10, 60_000, 1000, 5000);
        assertThat(dispatcher.computeBackoffMs(1)).isEqualTo(1000);
        assertThat(dispatcher.computeBackoffMs(2)).isEqualTo(2000);
        assertThat(dispatcher.computeBackoffMs(3)).isEqualTo(4000);
        assertThat(dispatcher.computeBackoffMs(4)).isEqualTo(5000);
        assertThat(dispatcher.computeBackoffMs(10)).isEqualTo(5000);
    }

    @Test
    void dispatcherSkipsWhenAtomicClaimFails() throws Exception {
        UUID id = UUID.randomUUID();
        when(txHelper.findDispatchableIds(any(), any(), eq(10))).thenReturn(List.of(id));
        when(txHelper.tryClaim(eq(id), any(), any(), eq("node-1"))).thenReturn(Optional.empty());

        OutboxDispatcher dispatcher = new OutboxDispatcher(txHelper, publisher, "node-1", 10, 60_000, 1000, 5000);
        int published = dispatcher.dispatchPendingBatch();

        assertThat(published).isZero();
        verify(publisher, never()).publish(any());
    }

    @Test
    void dispatcherRecordsSanitizedFailureAndBackoff() throws Exception {
        UUID id = UUID.randomUUID();
        OutboxEvent evt = new OutboxEvent(
                id, UUID.randomUUID(), "order.events", "order.confirmed", "1.0",
                "agg-1", "ORDER", "order-service", "corr-1", null, "{}", 5
        );
        when(txHelper.findDispatchableIds(any(), any(), eq(10))).thenReturn(List.of(id));
        when(txHelper.tryClaim(eq(id), any(), any(), eq("node-1"))).thenReturn(Optional.of(evt));
        doThrow(new RuntimeException("Broker unavailable password=hidden")).when(publisher).publish(evt);

        OutboxDispatcher dispatcher = new OutboxDispatcher(txHelper, publisher, "node-1", 10, 60_000, 1000, 5000);
        int published = dispatcher.dispatchPendingBatch();

        assertThat(published).isZero();
        verify(txHelper).markFailed(eq(id), eq(1), any(Instant.class), contains("[REDACTED]"));
        verify(txHelper, never()).markPublished(any(), any());
    }
}
