# ScaleFlow — Observability Guide (Stage 8)

All observability uses zero-cost, built-in Spring Boot tooling (SLF4J + Spring Boot Actuator + Micrometer). No paid APM or SaaS tracing platform is required.

## 1. Structured Logging & Correlation IDs
Every runnable service (`api-gateway`, `auth`, `inventory`, `order`, `payment`, `supplier`, `shipment`, `notification`) uses a consistent console log pattern:
```text
%d{yyyy-MM-dd'T'HH:mm:ss.SSSX} %-5level [%X{correlationId:-none}|%X{requestId:-none}] ${spring.application.name} %logger{36} - %msg%n
```
- **`correlationId`**: Propagated end-to-end across `api-gateway` -> downstream services (`RestClient`) -> `outbox_events` -> Kafka headers & envelopes -> `NotificationKafkaListener` MDC. Validated against `^[a-zA-Z0-9._-]{1,64}$` to block CRLF log injection.
- **`requestId`**: Unique per-hop UUID generated at each service boundary and returned in `X-Request-Id`.
- **Log Safety**: Raw passwords, JWTs, `Authorization` headers, and simulated email bodies are never logged. `OutboxDispatcher.sanitizeError(...)` strips CR/LF and redacts `password=`, `secret=`, `token=`, `authorization=`, and `bearer=` tokens before storing `last_error`.

## 2. Actuator Endpoints & Protection
| Endpoint | Exposure | Access | Purpose |
| :--- | :--- | :--- | :--- |
| `/actuator/health` (+ `/liveness`, `/readiness`) | All 8 services | Public (`show-details: when_authorized`) | Container/process probes, DB/Redis health |
| `/actuator/info` | All 8 services | Public | Service metadata |
| `/actuator/metrics` (+ `/{metric}`) | All 8 services | **`ROLE_ADMIN` only** | HTTP latency/count, JVM, HikariCP, outbox gauges |
| `/actuator/gateway` | `api-gateway` | **`ROLE_ADMIN` only** | Route inspection |

## 3. Outbox Micrometer Metrics
`OutboxMetrics` (`common-core`, bound automatically in `inventory`, `order`, `payment`, `supplier`, and `shipment` services) exposes:
- `scaleflow.outbox.events{status="pending"}`
- `scaleflow.outbox.events{status="processing"}`
- `scaleflow.outbox.events{status="failed"}`
- `scaleflow.outbox.events{status="published"}`

Query example (`ADMIN` JWT required):
```powershell
Invoke-RestMethod -Uri "http://localhost:8083/actuator/metrics/scaleflow.outbox.events" -Headers @{ Authorization = "Bearer $adminToken" }
```

## 4. Local vs Production Observability
- Local dev logs to console / `D:\ScaleFlow-tmp-logs\` with Micrometer simple/in-memory registry.
- Production deployments should add Prometheus scraping (`micrometer-registry-prometheus`), centralized JSON log shipping (e.g., Loki/ELK), and alerting on sustained `status="failed"` outbox counts or DLT growth.
