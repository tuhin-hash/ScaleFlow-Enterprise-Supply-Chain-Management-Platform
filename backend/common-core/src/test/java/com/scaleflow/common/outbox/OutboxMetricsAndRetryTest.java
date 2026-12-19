package com.scaleflow.common.outbox;

import com.scaleflow.common.resilience.IdempotentRetryExecutor;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.http.HttpStatus;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboxMetricsAndRetryTest {

    @Test
    void outboxMetricsRegistersAllStatusGauges() {
        OutboxEventRepository repo = mock(OutboxEventRepository.class);
        when(repo.countByStatus(OutboxStatus.PENDING)).thenReturn(3L);
        when(repo.countByStatus(OutboxStatus.PROCESSING)).thenReturn(1L);
        when(repo.countByStatus(OutboxStatus.FAILED)).thenReturn(2L);
        when(repo.countByStatus(OutboxStatus.PUBLISHED)).thenReturn(10L);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new OutboxMetrics(repo).bindTo(registry);

        assertThat(registry.get("scaleflow.outbox.events").tag("status", "pending").gauge().value()).isEqualTo(3.0);
        assertThat(registry.get("scaleflow.outbox.events").tag("status", "processing").gauge().value()).isEqualTo(1.0);
        assertThat(registry.get("scaleflow.outbox.events").tag("status", "failed").gauge().value()).isEqualTo(2.0);
        assertThat(registry.get("scaleflow.outbox.events").tag("status", "published").gauge().value()).isEqualTo(10.0);
    }

    @Test
    void idempotentRetryRetriesTransientFailureButNotClientErrors() {
        AtomicInteger attempts = new AtomicInteger();
        String result = IdempotentRetryExecutor.execute("read-op", 2, 10L, () -> {
            if (attempts.incrementAndGet() == 1) {
                throw new ResourceAccessException("transient timeout");
            }
            return "recovered";
        });
        assertThat(result).isEqualTo("recovered");
        assertThat(attempts.get()).isEqualTo(2);

        AtomicInteger badReqAttempts = new AtomicInteger();
        assertThatThrownBy(() -> IdempotentRetryExecutor.execute("bad-op", 3, 10L, () -> {
            badReqAttempts.incrementAndGet();
            throw HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad", null, null, null);
        })).isInstanceOf(HttpClientErrorException.class);
        assertThat(badReqAttempts.get()).isEqualTo(1);
    }
}
