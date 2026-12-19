package com.scaleflow.notification.controller;

import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.domain.NotificationStatus;
import com.scaleflow.notification.dto.NotificationDtos.*;
import com.scaleflow.notification.events.DomainNotificationEventHandler;
import com.scaleflow.notification.service.NotificationService;
import com.scaleflow.notification.service.NotificationTemplateService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real PostgreSQL 14 integration test for notification-service (scaleflow_notifications).
 */
@Tag("postgres")
@EnabledIfEnvironmentVariable(named = "POSTGRES_PASSWORD", matches = ".+")
@SpringBootTest
class NotificationPostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private NotificationTemplateService templateService;
    @Autowired private NotificationService notificationService;
    @Autowired private DomainNotificationEventHandler eventHandler;

    @Test
    void flywayMigrationsCreatedNotificationTablesOnPostgres() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );
        assertThat(tables).contains(
                "notifications", "notification_templates", "processed_notification_events", "flyway_schema_history"
        );
    }

    @Test
    void notificationPersistenceIdempotencyAndRetryWorkOnRealPostgres() {
        UUID recipientId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        String templateCode = "PG_TEST_" + recipientId.toString().substring(0, 6).toUpperCase();
        UUID templateId = null;
        UUID notifId = null;
        UUID evtNotifId = null;

        try {
            TemplateResponse tpl = templateService.create(new CreateTemplateRequest(
                    templateCode,
                    "PG Test Template",
                    NotificationChannel.EMAIL,
                    "Order {{orderNumber}} Update",
                    "Status for {{orderNumber}} is ready"
            ));
            templateId = tpl.id();

            String idemKey = "pg-idem-" + recipientId;
            NotificationResponse failed = notificationService.createAndDispatch(idemKey, new CreateNotificationRequest(
                    recipientId, "pgtest@example.com", "ORDER_CONFIRMED", NotificationChannel.EMAIL,
                    templateCode, Map.of("orderNumber", "ORD-PG-1"), null, null,
                    "ORDER", UUID.randomUUID(), 3, EmailSimulationMode.FAILURE
            ));
            notifId = failed.id();
            assertThat(failed.status()).isEqualTo(NotificationStatus.FAILED);

            // Idempotent replay returns same record
            NotificationResponse replay = notificationService.createAndDispatch(idemKey, new CreateNotificationRequest(
                    recipientId, "pgtest@example.com", "ORDER_CONFIRMED", NotificationChannel.EMAIL,
                    templateCode, Map.of("orderNumber", "ORD-PG-1"), null, null,
                    "ORDER", UUID.randomUUID(), 3, EmailSimulationMode.SUCCESS
            ));
            assertThat(replay.id()).isEqualTo(notifId);

            // Retry transitions to SENT
            NotificationResponse retried = notificationService.retryFailed(notifId, EmailSimulationMode.SUCCESS);
            assertThat(retried.status()).isEqualTo(NotificationStatus.SENT);
            assertThat(retried.retryCount()).isEqualTo(1);

            // Event handler deduplicates on real PostgreSQL
            NotificationResponse evt1 = eventHandler.handleEvent(new NotificationEventRequest(
                    eventId, "order.confirmed", recipientId, null, NotificationChannel.IN_APP,
                    Map.of("orderNumber", "ORD-PG-2"), null
            ));
            evtNotifId = evt1.id();
            NotificationResponse evt2 = eventHandler.handleEvent(new NotificationEventRequest(
                    eventId, "order.confirmed", recipientId, null, NotificationChannel.IN_APP,
                    Map.of("orderNumber", "ORD-PG-2"), null
            ));
            assertThat(evt2.id()).isEqualTo(evtNotifId);
        } finally {
            jdbcTemplate.update("DELETE FROM processed_notification_events WHERE event_id = ?", eventId);
            if (notifId != null) {
                jdbcTemplate.update("DELETE FROM notifications WHERE id = ?", notifId);
            }
            if (evtNotifId != null) {
                jdbcTemplate.update("DELETE FROM notifications WHERE id = ?", evtNotifId);
            }
            if (templateId != null) {
                jdbcTemplate.update("DELETE FROM notification_templates WHERE id = ?", templateId);
            }
        }
    }
}
