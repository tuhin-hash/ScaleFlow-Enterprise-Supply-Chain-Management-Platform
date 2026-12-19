# ScaleFlow – System Architecture

## 1. Architectural Vision & Principles

**ScaleFlow** is an Enterprise Supply Chain Management Platform designed around **domain-driven microservice boundaries**, **database-per-service isolation**, and **event-driven eventual consistency**.

### Core Design Principles
1. **Purposeful Service Boundaries**: Each service owns a distinct business capability and its own persistent state. No service shares tables or directly queries another service's database.
2. **No Distributed 2PC Transactions**: Cross-service workflows (such as order placement -> inventory reservation -> payment -> shipment) do **not** rely on distributed two-phase commit. Instead, ScaleFlow uses the **Saga pattern** with compensating transactions and the **Transactional Outbox pattern** for reliable event emission.
3. **Explicit Failure Handling**: Network calls use bounded timeouts and circuit breakers; Kafka consumers use idempotent event deduplication, exponential-backoff retries, and Dead-Letter Queues (DLQs).
4. **Edge Security & Zero-Trust Propagation**: The API Gateway terminates external traffic, enforces rate limits, validates JWT signatures, and propagates verified identity headers downstream.

---

## 2. High-Level System Diagram

```mermaid
flowchart LR
    Client["React + TypeScript SPA"] -->|"HTTPS / REST"| GW["API Gateway (8080)"]

    GW --> AUTH["Auth Service (8081)"]
    GW --> INV["Inventory Service (8082)"]
    GW --> ORD["Order Service (8083)"]
    GW --> PAY["Payment Service (8084)"]
    GW --> SUP["Supplier Service (8085)"]
    GW --> SHIP["Shipment Service (8086)"]
    GW --> NOTIF["Notification Service (8087)"]

    ORD -->|"Sync REST: Reserve / Release Stock"| INV

    ORD -->|"Outbox -> Kafka"| KAFKA[("Apache Kafka")]
    PAY -->|"Outbox -> Kafka"| KAFKA
    INV -->|"Outbox -> Kafka"| KAFKA
    SHIP -->|"Outbox -> Kafka"| KAFKA

    KAFKA -->|"order.*, payment.*, shipment.*, inventory.*"| NOTIF
    KAFKA -->|"payment.completed / payment.failed"| ORD
    KAFKA -->|"order.confirmed"| SHIP
    KAFKA -->|"order.confirmed / order.cancelled"| INV

    GW <--> REDIS[("Redis")]
    AUTH <--> REDIS
    INV <--> REDIS
```

---

## 3. Microservice Responsibilities & Justification

| Service | Port | Bounded Context & Responsibility | Why It Exists Separately |
| :--- | :--- | :--- | :--- |
| **API Gateway** | `8080` | Edge routing, CORS, Redis-backed rate limiting, JWT validation, correlation ID injection (`X-Correlation-Id`). | Decouples cross-cutting edge concerns from domain services and provides a single entry point for the frontend. |
| **Auth Service** | `8081` | User registration, login, BCrypt hashing, JWT access/refresh token lifecycle, RBAC (`ADMIN`, `PROCUREMENT_OFFICER`, `WAREHOUSE_MANAGER`, `SUPPLIER`, `CUSTOMER`). | Isolates sensitive credentials, token signing keys, and session revocation state from business domains. |
| **Product & Inventory Service** | `8082` | Product catalog, SKUs, warehouse stock levels, optimistic locking (`@Version`), stock reservation/commit/release, Redis caching. | High read-to-write ratio on catalog/stock requires independent scaling and Redis caching without coupling to order/payment load. |
| **Order Management Service** | `8083` | Order creation, lifecycle state machine, Saga coordination, transactional outbox for order events. | Centralizes order state transitions and compensation logic without bloating inventory or payment domains. |
| **Payment Simulation Service** | `8084` | Simulated payment execution, strict `Idempotency-Key` enforcement, configurable failure/latency simulation for testing. | Isolates financial/idempotency state and allows realistic failure injection without affecting core catalog or order reads. |
| **Supplier Service** | `8085` | Supplier registry, supplier product catalogue, purchase order lifecycle (`DRAFT`..`RECEIVED`/`CANCELLED`). | Isolates procurement and supplier catalogue state from customer fulfillment. |
| **Shipment Service** | `8086` | Customer order shipments, supplier inbound shipments, tracking timeline, idempotent inbound delivery receipt (`inventory-service` + `supplier-service`). | Logistics and tracking evolve independently from checkout/payment. |
| **Notification Service** | `8087` | In-app notifications, `SimulatedEmailProvider` (no real email), safe `{{variable}}` templates, idempotent `NotificationEventConsumer` (`DomainNotificationEventHandler`), bounded retry. | Isolates delivery retries and template rendering; ready for future Kafka consumer adapter. |

---

## 4. Communication Patterns

### 4.1 Synchronous REST (Bounded & Resilient)
Used only when the caller requires an immediate decision:
- **Client -> API Gateway -> Domain Services**: Standard request/response.
- **Order Service -> Inventory Service**: Synchronous `GET /api/v1/products/{id}`, `POST /api/v1/inventory/reservations`, and `POST /api/v1/inventory/reservations/{id}/release` via `InventoryClient` (`RestClient` with 2s connect / 3s read timeouts and correlation ID + JWT propagation).
- **Protection**: Bounded timeouts and explicit compensation (`releaseReservation`) on partial reservation failure without holding DB transactions open during remote HTTP calls.

## 4.2 Asynchronous Event-Driven Architecture (`EventPublisher` -> Future Kafka)
- **Decoupled Event Abstraction**: Business services depend on a shared `EventPublisher` interface (`common-core`) rather than coupling directly to Kafka client APIs.
- **Stage 7+ Apache Kafka & Transactional Outbox (Implemented)**:
  - Domain services (`inventory`, `order`, `payment`, `supplier`, `shipment`) persist versioned `DomainEvent` envelopes (`eventId`, `eventType`, `eventVersion`, `aggregateId`, `aggregateType`, `correlationId`, `causationId`, `occurredAt`, `producer`, `payload`) atomically into their local `outbox_events` table via `OutboxService.enqueue(...)` (`Propagation.MANDATORY`).
  - `OutboxDispatcher` polls committed rows, claims each atomically (`UPDATE ... WHERE id=? AND status=...`), publishes to **Apache Kafka 4.1.2 (KRaft)** outside the DB transaction with bounded exponential backoff, recovers stuck `PROCESSING` rows, and sanitizes errors (**at-least-once delivery**, NOT exactly-once).
  - Primary topics (`partitions=3`, `replication-factor=1` for single-node dev), each with `.retry` and `.dlt` counterparts: `inventory.events`, `order.events`, `payment.events`, `supplier.events`, `shipment.events`, `notification.events`.
  - `notification-service` consumes all 6 topics via `NotificationKafkaListener` (group `notification-service`, `AckMode.RECORD`, `DefaultErrorHandler` + `DeadLetterPublishingRecoverer` -> `*.dlt`, `processed_notification_events` deduplication).
  - `InMemoryEventPublisher` remains available strictly for isolated unit tests.
  - **Local vs Production Distinction**: Local dev uses single-node KRaft Kafka (`replication-factor=1`, `delete.topic.enable=false` on Windows) and Memurai Developer 4.1.2 (non-production license). Production requires multi-broker Kafka (`replication-factor >= 3`, `min.insync.replicas >= 2`) and clustered Redis with TLS/AUTH.

---

## 5. Consistency, Sagas & Failure Recovery

### 5.1 Order Fulfillment Saga (Implemented in Stages 3–4)
1. **Order Placement**: `order-service` fetches product snapshots from `inventory-service` and persists the order in `PENDING` state.
2. **Stock Reservation (Sync)**: `order-service` reserves stock via `inventory-service` (`@Version` optimistic locking). On partial failure, already-reserved items are released and the order is marked `FAILED`.
3. **Payment Execution (`PAYMENT_PENDING`)**: `order-service` transitions to `PAYMENT_PENDING` and invokes `payment-service` (`POST /api/v1/payments`) idempotently (`Idempotency-Key: order-pay-<orderId>`).
4. **Completion or Compensation**:
   - **On `SUCCEEDED`**: `order-service` stores `paymentId`, transitions to `CONFIRMED`, and emits `order.confirmed` via `EventPublisher` (`InMemoryEventPublisher` in Stages 1–4; Kafka in Stage 5+).
   - **On payment failure / timeout**: `order-service` releases all reserved inventory and transitions to `FAILED` (`compensationRequired=true` if any release fails).
   - **On paid cancellation**: `order-service` refunds via `payment-service` first; only on refund success does it release inventory and mark `CANCELLED`.

### 5.2 Transactional Outbox Pattern
Every service that publishes critical domain events writes the event payload into a local `outbox_events` table inside the **same ACID database transaction** as the domain entity update. A scheduled poller/relay publishes `PENDING` outbox rows to Kafka and marks them `SENT`. This guarantees **at-least-once delivery** without dual-write inconsistencies.

### 5.3 Idempotent Consumers, Retries & Dead-Letter Queues
- **Idempotent Consumers**: Consumers record processed `eventId` values in a `processed_events` table (unique constraint) so duplicate Kafka deliveries are safely ignored.
- **Retries & DLQ**: Spring Kafka `DefaultErrorHandler` retries transient failures with exponential backoff (e.g., 1s, 2s, 4s). After max attempts, the message is routed to `<topic>.dlq` for inspection and replay.

---

## 6. Caching Strategy (Redis / Memurai + Caffeine Test Fallback)

- **Distributed Redis Cache (Stage 7)**: `inventory-service` uses Spring Data Redis (`Lettuce`) with typed `Jackson2JsonRedisSerializer` (no polymorphic default typing), key prefix `scaleflow:inventory:`, `products` TTL `600s` (invalidated on create/update/deactivate), and read-only `inventorySummary` display TTL `60s`. **Stock reservations never read from Redis cache**; `InventoryReservationTxHelper` always queries PostgreSQL with `@Version` optimistic locking.
- **Local Caffeine Fallback**: Retained solely when `scaleflow.redis.enabled=false` (isolated H2 unit tests).
- **Distributed Auth & Edge State**: `auth-service` and `api-gateway` share Redis (`scaleflow:jwt:revoked:<jti>`) for fail-closed JTI revocation, and `api-gateway` runs atomic Lua fixed-window rate limiting (`scaleflow:rl:<bucket>:<client>`).

| Use Case | Service | Stage 1–5 (Caffeine) | Stage 6+ (Redis) | Invalidation |
| :--- | :--- | :--- | :--- | :--- |
| Product Catalog & Stock Summary | `inventory-service` | Local Caffeine (`TTL = 5m`) | Redis Cache-aside (`TTL = 5m`) | Explicit `@CacheEvict` on mutations |
| Revoked JWT `jti` Blacklist | `auth-service` / `api-gateway` | Local Caffeine (`TTL = 15m`) | Shared Redis key with token TTL | Added on logout; expires at token `exp` |
| Rate Limiting | `api-gateway` | In-memory / Gateway filter | Redis `RedisRateLimiter` | Sliding/token window expiry |

---

## 7. Observability & Health-Check Strategy
- **Actuator Endpoints**: Every service exposes `/actuator/health` (with `liveness` and `readiness` probes), `/actuator/info`, and `/actuator/metrics`.
- **Correlation IDs**: `api-gateway` generates a UUID `X-Correlation-Id` if absent, forwards it on all HTTP/Kafka headers, and services bind it to SLF4J MDC for structured JSON logging.
- **OpenAPI / Swagger**: Each backend service exposes OpenAPI 3 specs via `springdoc-openapi`, aggregated at the API Gateway for unified developer inspection.
