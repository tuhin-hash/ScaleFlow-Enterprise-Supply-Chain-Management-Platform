# ScaleFlow — Resilience & Failure Handling Design (Stage 8)

## 1. Inter-Service HTTP Resilience
- **Bounded Timeouts**: All `RestClient` instances configure `SimpleClientHttpRequestFactory` with `2s` connect timeout and `3–4s` read timeout.
- **No DB Transactions Across Remote Calls**: `OrderTxHelper`, `PaymentTxHelper`, and `ShipmentTxHelper` keep `@Transactional` blocks strictly local so remote HTTP latency never holds PostgreSQL connections open.
- **Selective Bounded Retries (`IdempotentRetryExecutor`)**:
  - Retries up to `2` total attempts with `150ms` linear backoff ONLY on transient failures (`ResourceAccessException`, `503 Service Unavailable`, `504 Gateway Timeout`).
  - Applied **exclusively to idempotent operations**: `inventory.getProduct`, `inventory.releaseReservation`, `order.getOrder`, `supplier.getPurchaseOrder`.
  - **Never** retries `4xx` responses or non-idempotent mutations (`reserveStock`, `adjustStock`, `receiveItems`).

## 2. Transactional Outbox & Kafka Failure Recovery
- **Atomic Persistence**: `OutboxService.enqueue(...)` enforces `Propagation.MANDATORY` inside the business transaction; if the business transaction rolls back, the outbox record rolls back with it.
- **At-Least-Once Dispatch**: `OutboxDispatcher` claims candidates via atomic conditional `UPDATE` (`status='PROCESSING'`), publishes outside any DB transaction (`acks=all`, `enable.idempotence=true`, `5s` bounded timeout), and marks `PUBLISHED` or `FAILED`.
- **Backoff & Stuck-Record Recovery**: Failed publishes increment `retry_count`, sanitize `last_error`, and schedule `next_attempt_at` with exponential backoff (`base=2s`, capped at `60s`, max `5` retries). Records stuck in `PROCESSING` longer than `60s` (`stale-processing-ms`) are automatically reclaimed.
- **Consumer Reliability & `.retry` Topics**:
  - `NotificationKafkaListener` uses `AckMode.RECORD`, `enable-auto-commit=false`, `auto-offset-reset=earliest`, and deduplicates via `processed_notification_events` (`event_id` PK).
  - Retries run in-container via `DefaultErrorHandler` + `ExponentialBackOffWithMaxRetries(3)` (`500ms`, `2.0x`, max `5s`), then route unrecoverable records to `*.dlt`. Poison-pill errors (`IllegalArgumentException`, `InvalidNotificationStateException`) skip retries and go straight to `*.dlt`.
  - Note: `*.retry` topics are **provisioned/reserved only** (not active retry routing) to preserve partition ordering and avoid extra-hop loop complexity on single-node Windows Kafka (`delete.topic.enable=false`).

## 3. Dependency Outage Policies
| Dependency | Component | Outage Behavior |
| :--- | :--- | :--- |
| **Redis (Memurai)** | `auth-service` & `api-gateway` JWT revocation | **Fail-closed (`HTTP 503`)** — never silently accepts potentially revoked tokens. |
| **Redis (Memurai)** | `api-gateway` auth rate-limit buckets (`login`, `register`, `refresh`) | **Fail-closed (`HTTP 503`)** by default (`RATE_LIMIT_AUTH_FAIL_OPEN=false`). |
| **Redis (Memurai)** | `api-gateway` general API rate-limit bucket | Fail-open with `WARN` log (`RATE_LIMIT_DEFAULT_FAIL_OPEN=true`). |
| **Redis (Memurai)** | `inventory-service` stock reservations | Unaffected — reservations always query PostgreSQL directly (`@Version`). |
| **Kafka** | Domain producers | Business writes still commit atomically with `outbox_events` (`PENDING`/`FAILED`); events publish automatically once Kafka recovers. |
| **PostgreSQL** | Stateful services | Readiness/health endpoints report `DOWN`; operations fail fast with sanitized `5xx` errors and roll back cleanly. |

## 4. Graceful Shutdown
All 8 runnable services configure `server.shutdown: graceful` and `spring.lifecycle.timeout-per-shutdown-phase: 20s` so in-flight HTTP requests and Kafka consumer commits drain cleanly before process exit.

## 5. Circuit Breaker Consideration
Full Resilience4j circuit breakers were intentionally omitted in Stage 8 to avoid adding heavy dependencies on top of bounded timeouts, selective idempotent retries, and Saga compensation. Adding per-client circuit breakers is recommended before high-concurrency multi-instance production rollout.
