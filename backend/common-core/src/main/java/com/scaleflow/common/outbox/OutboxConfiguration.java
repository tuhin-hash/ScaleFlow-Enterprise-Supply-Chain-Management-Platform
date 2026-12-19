package com.scaleflow.common.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import io.micrometer.core.instrument.MeterRegistry;

import java.util.UUID;

/**
 * Shared opt-in Outbox wiring imported by domain services owning an outbox_events table.
 */
@Configuration
@EnableScheduling
public class OutboxConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OutboxService outboxService(
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            @Value("${scaleflow.outbox.max-retries:5}") int maxRetries
    ) {
        return new OutboxService(outboxEventRepository, objectMapper, maxRetries);
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxTxHelper outboxTxHelper(OutboxEventRepository outboxEventRepository) {
        return new OutboxTxHelper(outboxEventRepository);
    }

    @Bean
    @ConditionalOnClass(MeterRegistry.class)
    @ConditionalOnMissingBean
    public OutboxMetrics outboxMetrics(OutboxEventRepository outboxEventRepository) {
        return new OutboxMetrics(outboxEventRepository);
    }

    @Bean
    @ConditionalOnProperty(name = "scaleflow.kafka.enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public OutboxPublisher kafkaOutboxPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${scaleflow.kafka.send-timeout-ms:5000}") long sendTimeoutMs
    ) {
        return new KafkaOutboxPublisher(kafkaTemplate, sendTimeoutMs);
    }

    @Bean
    @ConditionalOnProperty(name = "scaleflow.outbox.dispatcher-enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public OutboxDispatcher outboxDispatcher(
            OutboxTxHelper txHelper,
            OutboxPublisher outboxPublisher,
            @Value("${spring.application.name:scaleflow}") String appName,
            @Value("${scaleflow.outbox.batch-size:50}") int batchSize,
            @Value("${scaleflow.outbox.stale-processing-ms:60000}") long staleProcessingMs,
            @Value("${scaleflow.outbox.base-backoff-ms:2000}") long baseBackoffMs,
            @Value("${scaleflow.outbox.max-backoff-ms:60000}") long maxBackoffMs
    ) {
        String instanceId = appName + "-" + UUID.randomUUID().toString().substring(0, 8);
        return new OutboxDispatcher(
                txHelper,
                outboxPublisher,
                instanceId,
                batchSize,
                staleProcessingMs,
                baseBackoffMs,
                maxBackoffMs
        );
    }
}
