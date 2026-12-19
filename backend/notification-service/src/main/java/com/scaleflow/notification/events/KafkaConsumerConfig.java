package com.scaleflow.notification.events;

import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.notification.exception.InvalidNotificationStateException;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

/**
 * Configures Spring Kafka consumer container with manual record acknowledgment,
 * bounded exponential backoff retries, and Dead Letter Topic (*.dlt) routing.
 */
@Configuration
@ConditionalOnProperty(name = "scaleflow.kafka.enabled", havingValue = "true")
public class KafkaConsumerConfig {

    @Bean
    public DefaultErrorHandler notificationErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${scaleflow.kafka.consumer.max-retries:3}") int maxRetries,
            @Value("${scaleflow.kafka.consumer.initial-backoff-ms:500}") long initialBackoffMs,
            @Value("${scaleflow.kafka.consumer.backoff-multiplier:2.0}") double multiplier,
            @Value("${scaleflow.kafka.consumer.max-backoff-ms:5000}") long maxBackoffMs
    ) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new TopicPartition(ScaleFlowTopics.dltTopic(record.topic()), record.partition())
        );

        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(maxRetries);
        backOff.setInitialInterval(initialBackoffMs);
        backOff.setMultiplier(multiplier);
        backOff.setMaxInterval(maxBackoffMs);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);
        // Poison-pill / invalid contract errors go straight to DLT without futile retries
        errorHandler.addNotRetryableExceptions(
                IllegalArgumentException.class,
                InvalidNotificationStateException.class
        );
        return errorHandler;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory,
            DefaultErrorHandler notificationErrorHandler,
            @Value("${scaleflow.kafka.consumer.concurrency:1}") int concurrency
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setConcurrency(concurrency);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        factory.setCommonErrorHandler(notificationErrorHandler);
        return factory;
    }
}
