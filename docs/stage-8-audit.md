# ScaleFlow — Stage 8 Backend Hardening Audit

**Date:** 2026-12-19  
**Baseline Commit:** `dbd8337` (`feat(stage-7): integrate Kafka event streaming and Redis distributed services`)  
**Environment:** Windows 11, Java 21 (`D:\Java\jdk-21`), Spring Boot `3.4.3`, PostgreSQL `14.23` (`localhost:5434`), Apache Kafka `4.1.2` KRaft (`localhost:9092`), Memurai Developer `4.1.2` / Redis `7.2.5` (`localhost:6379`).

## 1. Real Weaknesses Identified

| ID | Area | Severity | Finding | Planned Fix |
| :--- | :--- | :--- | :--- | :--- |
| SEC-01 | Input Validation | HIGH | 6 controllers (`ProductController`, `OrderController`, `ShipmentController`, `PurchaseOrderController`, `SupplierController`, `NotificationController`) pass raw `sortBy` strings directly into `Sort.by(sortBy)`, causing HTTP 500 `PropertyReferenceException` and allowing entity property probing. | Introduce `SortValidator` in `common-core` with strict per-endpoint field allowlists returning HTTP `400 Bad Request`. |
| SEC-02 | Auth Session Security | HIGH | `AuthService.refresh(...)` rejects a reused/revoked refresh token individually without invalidating the user's remaining active refresh tokens (missing refresh-token reuse containment). | Add `RefreshTokenRepository.revokeAllActiveForUser(userId)`; revoke all active tokens and emit `TOKEN_REFRESH_REUSE` audit record when a revoked token is replayed. |
| SEC-03 | JWT Claim Validation | MEDIUM | `auth-service` `JwtService` did not emit or verify `iss`, `aud`, or `typ` claims, and `JwtAuthenticationFilter` / `JwtValidationFilter` did not reject missing/blank `roles` claims (risking `ROLE_null`). | Emit and enforce `iss=scaleflow-auth`, `aud=scaleflow-api`, `typ=access`, and reject blank `roles`/`sub`. |
| SEC-04 | Header Injection / Security Headers | MEDIUM | `CorrelationIdFilter` accepted unbounded `X-Correlation-Id` values without CRLF sanitization; baseline response headers (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Cache-Control: no-store`) were not explicitly set across services. | Sanitize `X-Correlation-Id` (`^[a-zA-Z0-9._-]{1,64}$`), add per-hop `X-Request-Id`, and register `SecurityHeadersFilter` + Gateway headers. |
| SEC-05 | Actuator RBAC | MEDIUM | `/actuator/metrics` and `/actuator/gateway` were accessible to any authenticated user (`CUSTOMER`) rather than restricted to `ADMIN`. | Restrict `/actuator/metrics/**` and `/actuator/gateway/**` to `ROLE_ADMIN` across all services and Gateway. |
| SEC-06 | Exception Handling | LOW-MED | `GlobalExceptionHandler` lacked explicit handlers for `IllegalArgumentException`, `MethodArgumentTypeMismatchException`, `MissingRequestHeaderException`, and `HttpMessageNotReadableException`, causing malformed requests to risk HTTP `500`. | Add sanitized HTTP `400` handlers in `GlobalExceptionHandler`. |
| OBS-01 | Outbox Observability | MEDIUM | No Micrometer gauges existed for `outbox_events` queue depth (`pending`, `processing`, `failed`, `published`) or dispatch success/failure visibility. | Add `OutboxMetrics` (`MeterBinder`) and structured console log pattern with `correlationId` / `requestId`. |
| REL-01 | Graceful Shutdown | MEDIUM | Only `notification-service` configured `server.shutdown: graceful`; the other 7 runnable services terminated in-flight requests abruptly on shutdown. | Enable `server.shutdown: graceful` (`20s` phase timeout) on all 8 services. |
| REL-02 | Transient HTTP Retries | MEDIUM | Inter-service `RestClient` calls had bounded timeouts (`2s`/`3-4s`) and correlation propagation, but no bounded retry for transient failures on idempotent reads/releases. | Add `IdempotentRetryExecutor` strictly for idempotent operations (never for non-idempotent mutations like `reserveStock` or `adjustStock`). |

## 2. Already Verified Solid (No Rewrite Needed)
- Per-service PostgreSQL 14 isolation across 7 databases with Flyway `ddl-auto: validate`.
- JPA `@Version` optimistic locking on `inventory_items`, `orders`, `payments`, `shipments` (reservations always read PostgreSQL, never Redis cache).
- Atomic Lua fixed-window rate limiting at `api-gateway` (`429` + `Retry-After`).
- Distributed Redis JWT JTI revocation storing only JTI keys with TTL and failing closed (`503`) on Redis outages.
- Transactional Outbox (`Propagation.MANDATORY`, atomic claim, stuck-`PROCESSING` recovery, bounded exponential backoff, secret redaction) with **at-least-once** delivery.

## 3. Kafka `.retry` Topics Evaluation (Honest Architecture Decision)
- The `*.retry` topics (`inventory.events.retry`, etc.) were provisioned in Stage 7 alongside `*.dlt`, while `notification-service` currently performs retries in-container via Spring Kafka `ExponentialBackOffWithMaxRetries(3)` before routing unrecoverable records to `*.dlt`.
- **Decision**: Retain in-container bounded backoff + `*.dlt` routing for Stage 8 and explicitly document `*.retry` topics as **provisioned/reserved, not active retry routing**.
- **Rationale**: In-container backoff preserves per-partition ordering, avoids extra-hop complexity and potential cross-topic infinite retry loops, and avoids topic-management churn under Windows' `delete.topic.enable=false` broker setting.
