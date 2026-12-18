# ScaleFlow Backend

Multi-module Java 21 / Spring Boot 3 microservices workspace (to be scaffolded in Phases 1–5):

- `config/` — Centralized Spring Boot & structured Logback configuration templates
- `common-core/` — Shared `ApiResponse<T>`, `GlobalExceptionHandler`, correlation ID filter, Kafka event envelope
- `api-gateway/` — Spring Cloud Gateway (port `8080`)
- `auth-service/` — Authentication & RBAC (port `8081`)
- `inventory-service/` — Product Catalog & Warehouse Inventory (port `8082`)
- `order-service/` — Order Management & Saga Coordinator (port `8083`)
- `payment-service/` — Idempotent Payment Simulation (port `8084`)
- `shipment-service/` — Supplier & Shipment Tracking (port `8085`)
- `notification-service/` — Event-Driven Notifications & DLQ (port `8086`)
