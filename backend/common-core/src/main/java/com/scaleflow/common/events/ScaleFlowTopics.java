package com.scaleflow.common.events;

import java.util.List;

/**
 * Centralized Kafka topic definitions and retry/DLT naming conventions.
 */
public final class ScaleFlowTopics {

    public static final String INVENTORY_EVENTS = "inventory.events";
    public static final String ORDER_EVENTS = "order.events";
    public static final String PAYMENT_EVENTS = "payment.events";
    public static final String SUPPLIER_EVENTS = "supplier.events";
    public static final String SHIPMENT_EVENTS = "shipment.events";
    public static final String NOTIFICATION_EVENTS = "notification.events";

    public static final String RETRY_SUFFIX = ".retry";
    public static final String DLT_SUFFIX = ".dlt";

    public static final List<String> ALL_PRIMARY_TOPICS = List.of(
            INVENTORY_EVENTS,
            ORDER_EVENTS,
            PAYMENT_EVENTS,
            SUPPLIER_EVENTS,
            SHIPMENT_EVENTS,
            NOTIFICATION_EVENTS
    );

    private ScaleFlowTopics() {
    }

    public static String retryTopic(String primaryTopic) {
        return primaryTopic + RETRY_SUFFIX;
    }

    public static String dltTopic(String primaryTopic) {
        return primaryTopic + DLT_SUFFIX;
    }
}
