# ScaleFlow – Enterprise Supply Chain Management Platform

ScaleFlow is a microservice-based Enterprise Supply Chain Management Platform built with **Java 21**, **Spring Boot 3**, **PostgreSQL**, **Redis**, **Apache Kafka**, and **React + TypeScript + Tailwind CSS**.

> **Current Status**: Phase 0 (Repository Audit, Architecture Design & Project Foundation) complete.

---

## Architecture & Documentation

- [System Architecture](docs/architecture.md) — Service boundaries, Saga & Transactional Outbox, Redis caching, Kafka eventing, observability
- [Database Design](docs/database-design.md) — Database-per-service ownership, Flyway migrations, optimistic locking, transaction boundaries
- [API & Event Design](docs/api-design.md) — Standard `ApiResponse<T>` envelope, REST endpoints, Kafka topic & DLQ contracts, OpenAPI
- [Security Design](docs/security-design.md) — JWT + Redis revocation, RBAC roles, gateway propagation, secret management
- [Engineering Standards](docs/engineering-standards.md) — Validation, exception handling, structured JSON logging, testing standards
- [Implementation Roadmap](docs/implementation-roadmap.md) — Phased delivery plan (Phases 0–7)

---

## Repository Structure

```text
ScaleFlow/
├── backend/
│   ├── config/                 # Shared Spring & Logback configuration templates
│   ├── common-core/            # Shared DTOs, ApiResponse, exception & logging utilities (Phase 1)
│   ├── api-gateway/            # Spring Cloud Gateway, rate limiting, JWT validation
│   ├── auth-service/           # Identity, JWT & refresh tokens, RBAC
│   ├── inventory-service/      # Product catalog, warehouse stock, reservations, Redis cache
│   ├── order-service/          # Order lifecycle, Saga orchestration, transactional outbox
│   ├── payment-service/        # Idempotent payment simulation & failure injection
│   ├── shipment-service/       # Supplier registry & shipment milestone tracking
│   └── notification-service/   # Kafka event consumer, audit log, retry & DLQ
├── frontend/                   # React + TypeScript + Tailwind CSS SPA (Phase 6)
├── infra/
│   └── postgres/               # Local multi-database initialization scripts
├── docs/                       # Architecture, DB, API, Security & Engineering docs
├── docker-compose.yml          # Local infrastructure (PostgreSQL, Redis, Kafka)
├── .env.example                # Environment variable template (never commit .env)
└── .gitignore
```

---

## Local Infrastructure Quickstart (Phase 1+)

1. Copy `.env.example` to `.env` and set local development credentials:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Start PostgreSQL, Redis, and Apache Kafka (KRaft mode):
   ```powershell
   docker compose up -d
   ```
3. Verify infrastructure health:
   ```powershell
   docker compose ps
   ```

## Health-Check Strategy

Every backend service exposes Spring Boot Actuator endpoints:
- `GET /actuator/health` (with `liveness` and `readiness` groups)
- `GET /actuator/info`
- `GET /actuator/metrics`
