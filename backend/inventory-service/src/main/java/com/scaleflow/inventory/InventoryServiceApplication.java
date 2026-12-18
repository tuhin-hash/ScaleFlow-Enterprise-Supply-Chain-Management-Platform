package com.scaleflow.inventory;

import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.events.InMemoryEventPublisher;
import com.scaleflow.common.exception.GlobalExceptionHandler;
import com.scaleflow.common.web.CorrelationIdFilter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@EnableCaching
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class})
public class InventoryServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(InventoryServiceApplication.class, args);
    }

    @Bean
    public EventPublisher eventPublisher(ApplicationEventPublisher springPublisher) {
        return new InMemoryEventPublisher(springPublisher);
    }
}
