package com.scaleflow.notification.events;

import com.scaleflow.notification.dto.NotificationDtos.NotificationEventRequest;
import com.scaleflow.notification.dto.NotificationDtos.NotificationResponse;

/**
 * Consumer abstraction for domain events that trigger notifications.
 * Stage 6 processes events via internal/in-memory dispatch; Stage 7+ can wire Kafka listeners to this interface.
 */
public interface NotificationEventConsumer {

    NotificationResponse handleEvent(NotificationEventRequest event);
}
