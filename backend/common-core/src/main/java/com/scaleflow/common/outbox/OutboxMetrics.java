package com.scaleflow.common.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

/**
 * Exposes per-service transactional outbox queue-depth metrics via Micrometer / Actuator.
 */
public class OutboxMetrics implements MeterBinder {

    private final OutboxEventRepository outboxRepository;

    public OutboxMetrics(OutboxEventRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (OutboxStatus status : OutboxStatus.values()) {
            Gauge.builder("scaleflow.outbox.events", outboxRepository, repo -> safeCount(repo, status))
                    .tag("status", status.name().toLowerCase())
                    .description("Number of transactional outbox events by status")
                    .register(registry);
        }
    }

    private double safeCount(OutboxEventRepository repo, OutboxStatus status) {
        try {
            return repo.countByStatus(status);
        } catch (RuntimeException ex) {
            return -1.0;
        }
    }
}
