# ScaleFlow – API & Event Contract Design

## 1. Standard REST API Envelope

All backend services return a uniform JSON envelope (`ApiResponse<T>`) so the React frontend and API consumers handle responses and errors predictably.

### Success Response
```json
{
  "success": true,
  "data": { ... },
  "error": null,
  "timestamp": "2026-12-18T13:45:00Z",
  "correlationId": "c7f1a4d2-89b1-4b11-9e12-112233445566",
  "path": "/api/v1/orders"
}
```

### Error Response
```json
{
  "success": false,
  "data": null,
  "error": {
    "code": "INSUFFICIENT_STOCK",
    "message": "Requested quantity exceeds available stock for SKU-1001",
    "details": [
      { "field": "items[0].quantity", "issue": "Available: 4, Requested: 10" }
    ]
  },
  "timestamp": "2026-12-18T13:45:00Z",
  "correlationId": "c7f1a4d2-89b1-4b11-9e12-112233445566",
  "path": "/api/v1/orders"
}
```

### Standard HTTP Status Codes
- `200 OK` / `201 Created` / `204 No Content`
- `400 Bad Request` – Bean Validation (`@Valid`) or malformed payload
- `401 Unauthorized` – Missing, expired, or invalid JWT
- `403 Forbidden` – Authenticated user lacks required role
- `404 Not Found` – Resource not found
- `409 Conflict` – Optimistic lock conflict, duplicate SKU/email, or invalid state transition
- `429 Too Many Requests` – Gateway rate limit exceeded
- `503 Service Unavailable` – Downstream circuit breaker open

---

## 2. Core REST Endpoints (Routed via API Gateway `/api/v1/...`)

### Auth Service (`/api/v1/auth`)
- `POST /api/v1/auth/register` – Register customer/supplier user
- `POST /api/v1/auth/login` – Authenticate and receive JWT access + refresh tokens
- `POST /api/v1/auth/refresh` – Rotate refresh token and issue new access token
- `POST /api/v1/auth/logout` – Revoke refresh token / blacklist current access token JTI
- `GET  /api/v1/auth/me` – Current authenticated user profile

### Product & Inventory Service (`/api/v1/categories`, `/api/v1/products`, `/api/v1/warehouses`, `/api/v1/inventory`)
- `GET  /api/v1/categories` & `POST /api/v1/categories` – List and create product categories
- `GET  /api/v1/products` – Search, filter (`query`, `categoryId`, `active`, `minPrice`, `maxPrice`), sort, and paginate products
- `GET  /api/v1/products/{id}` – Get product by ID (Caffeine cached)
- `POST /api/v1/products` / `PUT /api/v1/products/{id}` / `DELETE /api/v1/products/{id}` – Create, update, or deactivate product (`ADMIN`, `WAREHOUSE_MANAGER`)
- `GET  /api/v1/warehouses` / `POST /api/v1/warehouses` / `GET /api/v1/warehouses/{id}` – Warehouse management
- `GET  /api/v1/inventory/{productId}` – Stock availability across warehouses (Caffeine cached)
- `POST /api/v1/inventory/adjust` – Restock / manual adjustment (`ADMIN`, `WAREHOUSE_MANAGER`)
- `POST /api/v1/inventory/reservations` – Optimistic-locking stock reservation
- `POST /api/v1/inventory/reservations/{reservationId}/release` – Release reserved stock

### Order Management Service (`/api/v1/orders`)
- `POST /api/v1/orders` – Create order (requires `Idempotency-Key` header; fetches product snapshots & reserves stock via `inventory-service` REST API; returns `201 Created` on `CONFIRMED` or `200 OK` on idempotent replay)
  - Sample request: `{"items":[{"productId":"<uuid>","warehouseId":"<uuid>","quantity":2}],"currency":"USD"}`
- `GET  /api/v1/orders` – List orders (`CUSTOMER` sees own orders; `ADMIN` sees all; supports `status`, `fromDate`, `toDate`, `page`, `size`, `sortBy`, `sortDir`)
- `GET  /api/v1/orders/{id}` – Get order details, items, and status history
- `GET  /api/v1/orders/number/{orderNumber}` – Get order by order number
- `POST /api/v1/orders/{id}/cancel` – Cancel `PENDING`/`CONFIRMED` order & idempotently release reserved stock

### Payment Simulation Service (`/api/v1/payments`)
- `POST /api/v1/payments` – Execute simulated payment (requires `Idempotency-Key` header; supports `SIMULATED_CARD`, `SIMULATED_UPI`, `SIMULATED_BANK_TRANSFER` and deterministic `simulationMode`: `SUCCESS`, `DECLINED`, `TIMEOUT`, `FAILURE`; no real money)
- `GET  /api/v1/payments/{id}` – Retrieve payment details (owner or `ADMIN`)
- `GET  /api/v1/payments/order/{orderId}` – Retrieve payment by order ID (owner or `ADMIN`)
- `POST /api/v1/payments/{id}/refund` – Execute full or partial refund (requires `Idempotency-Key` header; enforces `totalRefunded <= payment.amount`)
- `GET  /api/v1/payments/{id}/transactions` – Retrieve payment transaction audit trail (`CHARGE` / `REFUND`)

### Supplier & Purchase Order Service (`/api/v1/suppliers`, `/api/v1/purchase-orders`)
- `POST /api/v1/suppliers` / `PUT /api/v1/suppliers/{id}` / `GET /api/v1/suppliers` – Register, update, search (`companyName`, `city`, `status`), activate/deactivate suppliers (`ADMIN`, `PROCUREMENT_MANAGER`, `PROCUREMENT_OFFICER`)
- `POST /api/v1/suppliers/{supplierId}/products` / `GET /api/v1/suppliers/{supplierId}/products` / `GET /api/v1/suppliers/products/{productId}` – Supplier product catalogue & pricing
- `POST /api/v1/purchase-orders` / `POST /api/v1/purchase-orders/{id}/submit` / `acknowledge` / `receive` / `cancel` – Purchase order procurement lifecycle

### Shipment Service (`/api/v1/shipments`)
- `POST /api/v1/shipments` – Create `CUSTOMER_ORDER` (validates `CONFIRMED` order) or `SUPPLIER_INBOUND` (validates `ACKNOWLEDGED`/`PARTIALLY_RECEIVED` PO) shipment
- `PUT  /api/v1/shipments/{id}/carrier` & `POST /api/v1/shipments/{id}/status` – Update carrier/tracking & advance shipment lifecycle
- `POST /api/v1/shipments/{id}/inbound-deliveries` – Idempotent inbound delivery receipt (`Idempotency-Key` required; adjusts stock in `inventory-service` and updates PO received quantities in `supplier-service`)
- `GET  /api/v1/shipments/{id}` / `/tracking/{trackingNumber}` / `/order/{orderId}` / `/purchase-order/{purchaseOrderId}` – Retrieve & track shipments

### Notification Service (`/api/v1/notifications`)
- `GET  /api/v1/notifications` – List authenticated recipient's notifications (filterable by `unreadOnly`, `status`; paginated & sorted)
- `GET  /api/v1/notifications/unread-count` – Retrieve unread notification count for authenticated recipient
- `POST /api/v1/notifications/{id}/read` & `POST /api/v1/notifications/read-all` – Mark one (owner-checked) or all `SENT` notifications as `READ`
- `POST /api/v1/notifications/internal/dispatch` – Idempotent internal notification creation/dispatch (`Idempotency-Key` header; `ADMIN`, `PROCUREMENT_MANAGER`, `WAREHOUSE_MANAGER`)
- `POST /api/v1/notifications/internal/events` – Process supported domain events (`NotificationEventConsumer`; `ADMIN`, `PROCUREMENT_MANAGER`, `WAREHOUSE_MANAGER`)
- `POST /api/v1/notifications/internal/{id}/retry` – Retry a `FAILED` notification within `maxRetries` (`ADMIN`, `SUPPORT`)
- `POST / PUT / GET /api/v1/notifications/templates/**` & `activate` / `deactivate` / `preview` – Template management & safe `{{variable}}` preview (`ADMIN`, `SUPPORT`)

---

## 3. Kafka Event Contracts (Stage 7)

All Kafka events use the versioned `DomainEvent<T>` envelope serialized as JSON:
```json
{
  "eventId": "uuid",
  "eventType": "order.confirmed",
  "eventVersion": "1.0",
  "aggregateId": "uuid",
  "aggregateType": "ORDER",
  "correlationId": "uuid",
  "causationId": "uuid-or-null",
  "occurredAt": "2026-12-19T15:00:00Z",
  "producer": "order-service",
  "payload": { "orderId": "...", "orderNumber": "...", "recipientId": "..." }
}
```

| Primary Topic | Producer | Consumer Group | Retry / DLT Topics |
| :--- | :--- | :--- | :--- |
| `inventory.events` | `inventory-service` (`outbox_events`) | `notification-service` | `inventory.events.retry` / `inventory.events.dlt` |
| `order.events` | `order-service` (`outbox_events`) | `notification-service` | `order.events.retry` / `order.events.dlt` |
| `payment.events` | `payment-service` (`outbox_events`) | `notification-service` | `payment.events.retry` / `payment.events.dlt` |
| `supplier.events` | `supplier-service` (`outbox_events`) | `notification-service` | `supplier.events.retry` / `supplier.events.dlt` |
| `shipment.events` | `shipment-service` (`outbox_events`) | `notification-service` | `shipment.events.retry` / `shipment.events.dlt` |
| `notification.events` | Internal / recovery | `notification-service` | `notification.events.retry` / `notification.events.dlt` |

Delivery guarantee is **at-least-once** (per-service transactional outbox + Kafka producer `acks=all`, `enable.idempotence=true`), paired with idempotent deduplication in `notification-service` (`processed_notification_events`).

---

## 4. OpenAPI / Swagger
Each microservice integrates `springdoc-openapi-starter-webmvc-ui` (or `webflux-ui` on Gateway) to expose `/v3/api-docs` and `/swagger-ui.html`.
