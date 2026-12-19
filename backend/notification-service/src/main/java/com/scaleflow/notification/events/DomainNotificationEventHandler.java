package com.scaleflow.notification.events;

import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.domain.ProcessedNotificationEvent;
import com.scaleflow.notification.dto.NotificationDtos.CreateNotificationRequest;
import com.scaleflow.notification.dto.NotificationDtos.NotificationEventRequest;
import com.scaleflow.notification.dto.NotificationDtos.NotificationResponse;
import com.scaleflow.notification.exception.InvalidNotificationStateException;
import com.scaleflow.notification.repository.ProcessedNotificationEventRepository;
import com.scaleflow.notification.service.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Idempotent event handler supporting verified ScaleFlow domain event contracts.
 */
@Service
public class DomainNotificationEventHandler implements NotificationEventConsumer {

    public static final Set<String> SUPPORTED_EVENT_TYPES = Set.of(
            "order.confirmed",
            "order.cancelled",
            "payment.completed",
            "payment.failed",
            "purchase-order.acknowledged",
            "shipment.picked_up",
            "shipment.in_transit",
            "shipment.delivered",
            "shipment.inbound-delivered",
            "inventory.low-stock"
    );

    private final ProcessedNotificationEventRepository processedEventRepository;
    private final NotificationService notificationService;

    public DomainNotificationEventHandler(
            ProcessedNotificationEventRepository processedEventRepository,
            NotificationService notificationService
    ) {
        this.processedEventRepository = processedEventRepository;
        this.notificationService = notificationService;
    }

    @Override
    @Transactional
    public NotificationResponse handleEvent(NotificationEventRequest event) {
        String eventType = event.eventType().trim().toLowerCase();
        if (!SUPPORTED_EVENT_TYPES.contains(eventType)) {
            throw new InvalidNotificationStateException("Unsupported notification eventType: " + event.eventType());
        }

        NotificationChannel channel = event.channel() != null ? event.channel() : NotificationChannel.IN_APP;
        String idempotencyKey = "evt:" + event.eventId();

        if (processedEventRepository.existsById(event.eventId())) {
            // Replay idempotently via NotificationService's (recipientId, channel, idempotencyKey) lookup
            return notificationService.createAndDispatch(idempotencyKey, buildRequest(event, eventType, channel));
        }

        NotificationResponse response = notificationService.createAndDispatch(idempotencyKey, buildRequest(event, eventType, channel));
        processedEventRepository.save(new ProcessedNotificationEvent(event.eventId(), eventType));
        return response;
    }

    private CreateNotificationRequest buildRequest(
            NotificationEventRequest event,
            String eventType,
            NotificationChannel channel
    ) {
        Map<String, Object> payload = event.payload() != null ? event.payload() : Map.of();
        String refType = resolveReferenceType(eventType);
        UUID refId = extractUuid(payload, "orderId", "paymentId", "purchaseOrderId", "shipmentId", "productId");
        String title = buildTitle(eventType);
        String message = buildMessage(eventType, payload);

        return new CreateNotificationRequest(
                event.recipientId(),
                event.recipientEmail(),
                eventType,
                channel,
                null,
                null,
                title,
                message,
                refType,
                refId,
                3,
                event.simulationMode()
        );
    }

    private String resolveReferenceType(String eventType) {
        if (eventType.startsWith("order.")) return "ORDER";
        if (eventType.startsWith("payment.")) return "PAYMENT";
        if (eventType.startsWith("purchase-order.")) return "PURCHASE_ORDER";
        if (eventType.startsWith("shipment.")) return "SHIPMENT";
        if (eventType.startsWith("inventory.")) return "INVENTORY";
        return "SYSTEM";
    }

    private UUID extractUuid(Map<String, Object> payload, String... keys) {
        for (String key : keys) {
            Object val = payload.get(key);
            if (val != null) {
                try {
                    return UUID.fromString(String.valueOf(val));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return null;
    }

    private String buildTitle(String eventType) {
        return switch (eventType) {
            case "order.confirmed" -> "Order Confirmed";
            case "order.cancelled" -> "Order Cancelled";
            case "payment.completed" -> "Payment Successful";
            case "payment.failed" -> "Payment Failed";
            case "purchase-order.acknowledged" -> "Purchase Order Acknowledged";
            case "shipment.picked_up", "shipment.in_transit" -> "Shipment Dispatched";
            case "shipment.delivered", "shipment.inbound-delivered" -> "Shipment Delivered";
            case "inventory.low-stock" -> "Low Stock Alert";
            default -> "ScaleFlow Notification";
        };
    }

    private String buildMessage(String eventType, Map<String, Object> payload) {
        return switch (eventType) {
            case "order.confirmed" -> "Order " + payload.getOrDefault("orderNumber", payload.getOrDefault("orderId", "")) + " has been confirmed.";
            case "order.cancelled" -> "Order " + payload.getOrDefault("orderNumber", payload.getOrDefault("orderId", "")) + " has been cancelled.";
            case "payment.completed" -> "Payment " + payload.getOrDefault("paymentId", "") + " completed successfully.";
            case "payment.failed" -> "Payment failed for order " + payload.getOrDefault("orderId", "") + ".";
            case "purchase-order.acknowledged" -> "Purchase order " + payload.getOrDefault("purchaseOrderId", "") + " was acknowledged by supplier.";
            case "shipment.picked_up", "shipment.in_transit" -> "Shipment " + payload.getOrDefault("shipmentId", "") + " is now in transit.";
            case "shipment.delivered", "shipment.inbound-delivered" -> "Shipment " + payload.getOrDefault("shipmentId", "") + " has been delivered.";
            case "inventory.low-stock" -> "Low stock detected for product " + payload.getOrDefault("productId", "") + " (available=" + payload.getOrDefault("availableQty", "0") + ").";
            default -> "Event " + eventType + " processed.";
        };
    }
}
