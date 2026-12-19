package com.scaleflow.notification.provider;

import com.scaleflow.notification.dto.NotificationDtos.EmailSimulationMode;

/**
 * Abstraction for email delivery.
 * Stage 6 uses SimulatedEmailProvider; no external SMTP/Gmail/paid provider is called.
 */
public interface EmailProvider {

    EmailDeliveryResult send(String recipientEmail, String subject, String body, EmailSimulationMode simulationMode);

    record EmailDeliveryResult(boolean succeeded, String providerMessageId, String sanitizedError) {
    }
}
