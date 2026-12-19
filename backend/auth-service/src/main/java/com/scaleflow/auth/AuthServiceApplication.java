package com.scaleflow.auth;

import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.events.InMemoryEventPublisher;
import com.scaleflow.common.exception.GlobalExceptionHandler;
import com.scaleflow.common.web.CorrelationIdFilter;
import com.scaleflow.common.web.SecurityHeadersFilter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@EnableCaching
@ConfigurationPropertiesScan
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class, SecurityHeadersFilter.class})
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }

    @Bean
    public EventPublisher eventPublisher(ApplicationEventPublisher springPublisher) {
        return new InMemoryEventPublisher(springPublisher);
    }
}
