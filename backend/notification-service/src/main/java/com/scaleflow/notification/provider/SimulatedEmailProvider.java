package com.scaleflow.notification.provider;

import com.scaleflow.notification.dto.NotificationDtos.EmailSimulationMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Deterministic simulated email provider for development and automated testing.
 * Does NOT send real emails or log sensitive email body content.
 */
@Component
public class SimulatedEmailProvider implements EmailProvider {

    private static final Logger log = LoggerFactory.getLogger(SimulatedEmailProvider.class);

    @Override
    public EmailDeliveryResult send(String recipientEmail, String subject, String body, EmailSimulationMode simulationMode) {
        if (recipientEmail == null || recipientEmail.isBlank()) {
            return new EmailDeliveryResult(false, null, "Recipient email is missing for EMAIL channel");
        }
        EmailSimulationMode mode = simulationMode != null ? simulationMode : EmailSimulationMode.SUCCESS;
        if (mode == EmailSimulationMode.FAILURE) {
            log.warn("[SimulatedEmailProvider] Simulated email delivery FAILED (no real email sent)");
            return new EmailDeliveryResult(false, null, "Simulated email provider delivery failure");
        }
        String msgId = "SIM-MAIL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("[SimulatedEmailProvider] Simulated email delivery SUCCEEDED messageId={} (no real email sent)", msgId);
        return new EmailDeliveryResult(true, msgId, null);
    }
}
