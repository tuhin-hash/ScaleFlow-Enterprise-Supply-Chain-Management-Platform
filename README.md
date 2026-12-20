# ScaleFlow – Enterprise Supply Chain Management Platform

ScaleFlow is a microservice-based Enterprise Supply Chain Management Platform built with **Java 21**, **Spring Boot 3**, **PostgreSQL 14**, **Apache Kafka 4.1.2 (KRaft)** with **Transactional Outbox**, **Redis/Memurai 4.1.2** (caching, distributed rate limiting, JWT JTI revocation), and **React + TypeScript + Tailwind CSS**.

**Docker is not required for development.** ScaleFlow runs natively on Windows using a portable JDK 21 on `D:\`, Maven Wrapper, Apache Kafka on `D:\Kafka`, Memurai Developer on `D:\Memurai`, Node.js/npm, and the local PostgreSQL 14 service.

---

## Architecture & Documentation

- [System Architecture](docs/architecture.md) — Service boundaries, Caffeine caching, `EventPublisher` abstraction, Saga & Outbox, future Kafka/Redis
- [Database Design](docs/database-design.md) — PostgreSQL 14 database-per-service ownership, Flyway migrations, transaction boundaries
- [API & Event Design](docs/api-design.md) — Standard `ApiResponse<T>` envelope, REST endpoints, event contracts, OpenAPI
- [Security Design](docs/security-design.md) — JWT + Redis revocation, RBAC roles, gateway propagation, secret management
- [Stage 8 Audit](docs/stage-8-audit.md) · [Security Review](docs/security-review.md) · [Observability](docs/observability.md) · [Resilience](docs/resilience-design.md) · [Performance Baseline](docs/performance-report.md) · [Integration Testing](docs/integration-testing.md)
- [Demo Walkthrough & Capgemini Interview Guide](docs/demo-and-interview-guide.md) — Mermaid architecture diagram, 5-minute demo flow, and interview Q&A
- [Engineering Standards](docs/engineering-standards.md) — Validation, exception handling, structured JSON logging, testing standards
- [Implementation Roadmap](docs/implementation-roadmap.md) — Staged Docker-free delivery plan

---

## Native Windows Development Setup (No Docker)

### Tooling & Cache Locations (`D:\` Drive Preserved)
- **JDK 21**: Portable Eclipse Temurin JDK 21 at `D:\Java\jdk-21`
- **Maven Wrapper & Repository**: `backend\mvnw.cmd` with local repository at `D:\.m2` (`backend\.mvn\maven.config`)
- **npm Cache**: `D:\npm-cache` (`frontend\.npmrc`)
- **PostgreSQL 14**: Existing Windows service `postgresql-x64-14` on `localhost:5434`
- **Apache Kafka 4.1.2 (KRaft)**: `D:\Kafka` (`localhost:9092`, controller `9093`, data `D:\Kafka\data`, logs `D:\Kafka\logs`, `delete.topic.enable=false` on Windows). Provision topics via `.\scripts\init-kafka-topics.ps1`.
- **Memurai Developer 4.1.2 (Redis 7.2.5 compatible)**: `D:\Memurai` (`127.0.0.1:6379`, data `D:\Memurai\data`)

### Starting Local Kafka & Memurai
```powershell
# Start Memurai (Redis-compatible)
& "D:\Memurai\Memurai\memurai.exe" "D:\Memurai\Memurai\memurai.conf"

# Start Apache Kafka 4.1.2 (KRaft single-node; KAFKA_HEAP_OPTS skips Windows 11 wmic check)
$env:JAVA_HOME = "D:\Java\jdk-21"; $env:LOG_DIR = "D:\Kafka\logs"; $env:KAFKA_HEAP_OPTS = "-Xmx1G -Xms1G"
& "D:\Kafka\bin\windows\kafka-server-start.bat" "D:\Kafka\config\server.properties"

# Provision primary, retry, and DLT topics (idempotent)
.\scripts\init-kafka-topics.ps1
```

### Session Setup
Run the project-local environment script in PowerShell (does not modify global Windows environment variables):
```powershell
. .\scripts\dev-env.ps1
```

### Environment Variables
Copy `.env.example` to `.env` (never commit `.env`) and supply your local PostgreSQL credentials and JWT secret:
```powershell
Copy-Item .env.example .env
```

### Database Initialization
Run [init-databases.sql](file:///D:/capgemini2/infra/postgres/init-databases.sql) against PostgreSQL 14 (`localhost:5434`) as a PostgreSQL superuser to create the isolated per-service databases (`scaleflow_auth`, `scaleflow_inventory`, etc.).

### Running Services Locally (Stages 1–6)
```powershell
. .\scripts\dev-env.ps1
. .\scripts\load-env.ps1
cd backend
.\mvnw.cmd -pl auth-service -am spring-boot:run
.\mvnw.cmd -pl inventory-service -am spring-boot:run
.\mvnw.cmd -pl payment-service -am spring-boot:run
.\mvnw.cmd -pl order-service -am spring-boot:run
.\mvnw.cmd -pl supplier-service -am spring-boot:run
.\mvnw.cmd -pl shipment-service -am spring-boot:run
.\mvnw.cmd -pl notification-service -am spring-boot:run
.\mvnw.cmd -pl api-gateway -am spring-boot:run
```

### Implemented Services
- `auth-service` (`8081`): Registration, login, BCrypt, JWT access/refresh tokens, RBAC, Flyway (`scaleflow_auth`)
- `inventory-service` (`8082`): Categories, products (SKU uniqueness, search/filter/pagination), warehouses, stock adjustments, `@Version` optimistic-locking reservations & releases, Caffeine cache, Flyway (`scaleflow_inventory`)
- `order-service` (`8083`): Order creation with server-side pricing & snapshots, `Idempotency-Key` enforcement, lifecycle (`PENDING`/`PAYMENT_PENDING`/`CONFIRMED`/`CANCELLED`/`FAILED`), REST `InventoryClient` & `PaymentClient` Saga orchestration with compensation/refund, Flyway (`scaleflow_orders`)
- `payment-service` (`8084`): Simulated payment processing (`SimulatedPaymentProvider` — no real money), idempotency, transaction audit trail, full & partial refunds, Flyway (`scaleflow_payments`)
- `supplier-service` (`8085`): Supplier registry, supplier product catalogue, purchase order lifecycle (`DRAFT`/`SUBMITTED`/`ACKNOWLEDGED`/`PARTIALLY_RECEIVED`/`RECEIVED`/`CANCELLED`), Flyway (`scaleflow_suppliers`)
- `shipment-service` (`8086`): Customer order shipments, supplier inbound shipments, tracking timeline, idempotent inbound delivery receipt integrating `inventory-service` & `supplier-service` via REST, Flyway (`scaleflow_shipments`)
- `notification-service` (`8087`): In-app notifications, `SimulatedEmailProvider` (no real email), safe `{{variable}}` templates, idempotent `NotificationEventConsumer` (`DomainNotificationEventHandler`), bounded retry, Flyway (`scaleflow_notifications`)
- `api-gateway` (`8080`): Central routing, JWT validation, correlation ID injection, structured JSON error responses

### Running the 3D Frontend (Stage 9)
```powershell
cd frontend
npm --cache D:\npm-cache install
npm run dev       # http://localhost:5173 (CORS configured on API Gateway :8080)
npm test          # Vitest suite (9/9 passing)
npm run build     # TypeScript + Vite production build
```

### Health-Check Strategy
Every backend service exposes Spring Boot Actuator endpoints:
- `GET /actuator/health` (with `liveness` and `readiness` groups)
- `GET /actuator/info`
- `GET /actuator/metrics` (`ROLE_ADMIN` only)

*(Note: `docker-compose.yml` is kept strictly as an optional future deployment reference.)*
