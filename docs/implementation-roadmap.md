# ScaleFlow – Implementation Roadmap

This roadmap breaks ScaleFlow delivery into incremental, verifiable milestones. Each milestone concludes with automated tests and a clean Git commit on `main`.

---

## Phase 0: Repository Audit & Project Foundation (Current)
- Environment & GitHub repository audit
- Architecture, database, API, security, and roadmap documentation (`docs/`)
- Root project structure (`backend/`, `frontend/`, `infra/`), `.gitignore`, `.env.example`, `docker-compose.yml`
- Engineering standards and health-check strategy

## Phase 1: Shared Core Library & Infrastructure Bring-Up
- Start PostgreSQL (multi-DB init script), Redis, and Apache Kafka via Docker Compose
- Create shared Maven parent POM (`backend/pom.xml`) and `common-core` module (`ApiResponse`, `GlobalExceptionHandler`, correlation ID filter, Kafka event envelope)
- Verify `api-gateway` and `auth-service` boot with `/actuator/health`

## Phase 2: Authentication & API Gateway
- Implement `auth-service` (Flyway schema, BCrypt, JWT access/refresh tokens, Redis revocation, RBAC)
- Implement `api-gateway` (routing, CORS, JWT filter, Redis rate limiter, Swagger aggregation)
- Unit & integration tests for auth flows and gateway security

## Phase 3: Product & Inventory Service
- Implement `inventory-service` (catalog CRUD, warehouse stock, `@Version` optimistic locking, reservation/commit/release endpoints, Redis caching + invalidation)
- Unit & concurrency tests for stock reservation and cache eviction

## Phase 4: Order & Payment Saga
- Implement `order-service` (order state machine, sync inventory reservation, transactional outbox)
- Implement `payment-service` (idempotent payment execution, failure simulation mode, outbox)
- End-to-end Saga verification: happy path (`CONFIRMED`) and compensation path (`payment.failed` -> stock released)

## Phase 5: Supplier, Shipment & Notification Services
- Implement `shipment-service` (supplier CRUD, shipment creation on `order.confirmed`, milestone tracking)
- Implement `notification-service` (Kafka consumers, retry + DLQ handling, notification audit log)
- Integration tests for Kafka DLQ routing and idempotent consumption

## Phase 6: React + TypeScript Frontend
- Initialize Vite + React + TypeScript + Tailwind CSS app in `frontend/`
- Implement role-aware dashboards (Customer Catalog/Orders, Warehouse Inventory, Supplier Shipments, Admin Overview)
- Connect to `api-gateway` with JWT refresh interceptor

## Phase 7: End-to-End Verification & Polish
- Full Docker Compose stack smoke test
- Unit & integration test suite verification across all modules
- Final documentation and demo readiness review
