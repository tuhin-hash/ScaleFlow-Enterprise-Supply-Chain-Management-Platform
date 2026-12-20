# ScaleFlow – Implementation Roadmap (Docker-Free Native Windows)

This roadmap delivers ScaleFlow incrementally on native Windows (**JDK 21 on `D:\`**, **PostgreSQL 14 on `localhost:5434`**, **Maven Wrapper (`D:\.m2`)**, **Node.js/npm (`D:\npm-cache`)**). Docker is not required.

---

## Phase 0 & 0.5: Audit, Architecture & Environment Preparation (Completed)
- Environment & GitHub repository audit
- Architecture, database, API, security, and engineering standards documentation
- Maven Wrapper (`D:\.m2`), npm cache (`D:\npm-cache`), and session env script (`scripts/dev-env.ps1`)

## Phase 0.6 & Stage 1: Docker-Free Migration, Auth Service & API Gateway (Current)
- Portable Eclipse Temurin JDK 21 on `D:\Java\jdk-21`
- Update architecture & developer docs for Docker-free workflow (Caffeine + `EventPublisher` abstraction)
- Multi-module Maven parent (`backend/pom.xml`) and `common-core` (`ApiResponse`, `GlobalExceptionHandler`, `EventPublisher`, `InMemoryEventPublisher`)
- `auth-service` (port `8081`): registration, login, BCrypt, JWT access/refresh tokens, RBAC, Flyway migrations, audit logs
- `api-gateway` (port `8080`): Spring Cloud Gateway routing, JWT validation filter, consistent JSON error responses, `/actuator/health`
- Unit & integration tests (JUnit 5 + Mockito)

## Stage 2: Product & Inventory Service (Completed)
- `inventory-service` (port `8082`): categories, product CRUD, SKU uniqueness, search/filter/pagination, warehouse management, stock adjustments, `@Version` optimistic locking reservations & releases, Caffeine caching + invalidation, Flyway migrations (`scaleflow_inventory`), JWT/RBAC, OpenAPI, unit/controller/concurrency/PostgreSQL tests

## Stage 3: Order Management Service (Completed)
- `order-service` (port `8083`): Flyway schema (`scaleflow_orders`), server-side pricing & snapshots, `Idempotency-Key` enforcement, lifecycle state machine (`PENDING`/`CONFIRMED`/`CANCELLED`/`FAILED`), REST `InventoryClient` Saga orchestration with compensation, unit/client/controller/PostgreSQL 14 tests

## Stage 4: Payment Simulation Service & Saga (Completed)
- `payment-service` (port `8084`): Flyway schema (`scaleflow_payments`), `PaymentProvider` / `SimulatedPaymentProvider` (deterministic `SUCCESS`/`DECLINED`/`TIMEOUT`/`FAILURE`), idempotency, transaction history, full & partial refunds, JWT/RBAC, unit/controller/PostgreSQL 14 tests
- `order-service` (`V2` Flyway migration): `PAYMENT_PENDING` state, `PaymentClient` integration, inventory compensation on payment failure/timeout, refund-before-cancel on paid orders

## Stage 5: Supplier & Shipment Management Services (Completed)
- `supplier-service` (`8085`): supplier registry, supplier product catalogue, purchase order lifecycle (`DRAFT`..`RECEIVED`/`CANCELLED`), Flyway (`scaleflow_suppliers`)
- `shipment-service` (`8086`): customer & inbound shipments, tracking history, idempotent inbound delivery receipt integrating `inventory-service` + `supplier-service`, Flyway (`scaleflow_shipments`)
## Stage 6: Notification Service (Completed)
- `notification-service` (`8087`): Flyway (`scaleflow_notifications`), in-app notifications, `SimulatedEmailProvider` (no real emails), safe `{{variable}}` templates, idempotent `NotificationEventConsumer` (`DomainNotificationEventHandler`), bounded retry, JWT/RBAC & ownership enforcement, Gateway `/api/v1/notifications/**` route, unit/controller/PostgreSQL 14 tests

## Stage 7: Kafka Event Streaming & Redis Distributed Services (Completed)
- Local native Windows infrastructure on `D:\`: **Apache Kafka 4.1.2** (KRaft single-node, `localhost:9092`, `delete.topic.enable=false`) and **Memurai Developer 4.1.2** (Redis 7.2.5 compatible, `localhost:6379`)
- Versioned `DomainEvent` envelope (`eventId`, `eventType`, `eventVersion`, `aggregateId`, `aggregateType`, `correlationId`, `causationId`, `occurredAt`, `producer`, `payload`) + `ScaleFlowTopics` (`inventory.events`, `order.events`, `payment.events`, `supplier.events`, `shipment.events`, `notification.events`, plus `.retry` and `.dlt`)
- Per-service **Transactional Outbox** (`outbox_events`) with `Propagation.MANDATORY`, atomic claim, stuck-`PROCESSING` recovery, bounded exponential backoff, error sanitization, and **at-least-once** delivery across `inventory`, `order`, `payment`, `supplier`, and `shipment` services
- `notification-service`: real `NotificationKafkaListener` (`AckMode.RECORD`, `DefaultErrorHandler`, `DeadLetterPublishingRecoverer` -> `*.dlt`, `processed_notification_events` deduplication)
- **Redis (Lettuce)**: product cache-aside + invalidation + TTL in `inventory-service` (never used to authorize stock reservations), atomic Lua distributed rate limiting (`429` + `Retry-After`) in `api-gateway`, and fail-closed distributed JWT JTI revocation (`scaleflow:jwt:revoked:<jti>`) across `auth-service` and `api-gateway`
- Verified real PostgreSQL 14.23, Kafka 4.1.2, and Memurai 4.1.2 integration tests + 5 E2E notification flows

## Stage 8: Enterprise Backend Hardening & Production Readiness (Completed)
- Security hardening: `SortValidator` allowlists on all 6 paginated controllers, refresh-token reuse containment (`noRollbackFor = InvalidTokenException`), JWT `iss`/`aud`/`typ` & non-blank `roles` checks, CRLF-safe `CorrelationIdFilter` + `X-Request-Id`, `SecurityHeadersFilter`, `GatewayActuatorSecurityFilter` (`WebFilter` locking `/actuator/metrics` and `/actuator/gateway` to `ADMIN`), `NoResourceFoundException` -> `404`
- Observability & resilience: `OutboxMetrics` Micrometer gauges (`pending`/`processing`/`failed`/`published`), consistent structured `correlationId|requestId` logging, `server.shutdown: graceful` (`20s`) across all 8 services, `IdempotentRetryExecutor` strictly on idempotent HTTP reads/releases
- Live 8-process E2E verification + real local performance baseline (`docs/stage-8-audit.md`, `docs/security-review.md`, `docs/observability.md`, `docs/resilience-design.md`, `docs/performance-report.md`, `docs/integration-testing.md`)

## Stage 9: Immersive 3D React + TypeScript Frontend (Completed)
- Vite 6 + React 18 + TypeScript + Tailwind CSS + Three.js (`@react-three/fiber` v8 / `@react-three/drei` v9) + GSAP ScrollTrigger + Recharts SPA in `frontend/`
- Interactive 3D digital twin modules (`HeroLogisticsCore`, `GlobalSupplyGlobe`, `WarehouseDigitalTwin`, `ShipmentTracker3D`, `InventoryShowcase3D`, `AuthCube3D`) with visibility-paused rendering, adaptive DPR, reduced-motion support, and `Fallback2D`
- All 12 pages wired to the live Spring Cloud Gateway (`:8080`) with JWT refresh rotation, RBAC, and Vitest suite (`9/9` tests passing)

## Stage 10: Final End-to-End, Browser, Performance & Demo Release (Completed)
- Full 8-service + Vite preview startup & health verification (`8080`–`8087`, `:5173`)
- Real browser WebGL visual inspection across desktop (`1440x900`) and mobile (`390x844`), 360° drag rotation, GSAP ScrollTrigger, and reduced-motion/quality toggles
- Full 8-service E2E, RBAC matrix, cross-user IDOR isolation, refresh-token reuse containment, and logout JTI revocation verification
- Stage 10.4 fixes (`management.endpoints.web.cors` on `api-gateway`, clean `fetch` health probe, staggered 3D shipment labels)
- Concurrent performance benchmark (`205.9 req/s` Gateway health @ 16 conc, `97.5 req/s` Redis product read @ 8 conc, `0.0%` error rate) + [Demo & Interview Guide](demo-and-interview-guide.md)
