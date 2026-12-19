package com.scaleflow.shipment;

import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.events.InMemoryEventPublisher;
import com.scaleflow.common.exception.GlobalExceptionHandler;
import com.scaleflow.common.outbox.OutboxConfiguration;
import com.scaleflow.common.web.CorrelationIdFilter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication
@EntityScan(basePackages = {"com.scaleflow.shipment.domain", "com.scaleflow.common.outbox"})
@EnableJpaRepositories(basePackages = {"com.scaleflow.shipment.repository", "com.scaleflow.common.outbox"})
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class, com.scaleflow.common.web.SecurityHeadersFilter.class, OutboxConfiguration.class})
public class ShipmentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShipmentServiceApplication.class, args);
    }

    @Bean
    public EventPublisher eventPublisher(ApplicationEventPublisher springPublisher) {
        return new InMemoryEventPublisher(springPublisher);
    }
}
