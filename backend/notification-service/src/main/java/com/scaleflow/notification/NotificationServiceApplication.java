package com.scaleflow.notification;

import com.scaleflow.common.exception.GlobalExceptionHandler;
import com.scaleflow.common.web.CorrelationIdFilter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class, com.scaleflow.common.web.SecurityHeadersFilter.class})
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}
