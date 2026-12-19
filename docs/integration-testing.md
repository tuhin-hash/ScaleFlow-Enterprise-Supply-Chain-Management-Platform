# ScaleFlow — Integration & End-to-End Testing Guide

## 1. Automated Reactor Verification
Run the full 10-module Maven reactor (includes unit tests, H2 controller integration tests, real PostgreSQL 14.23 tests, real Apache Kafka 4.1.2 tests, and real Memurai 4.1.2 tests):

```powershell
. .\scripts\dev-env.ps1
. .\scripts\load-env.ps1
$env:SUPPLIER_POSTGRES_READY = "true"
cd backend
.\mvnw.cmd verify
```

### Real-Infrastructure Test Suites
| Module | Test Class | Real Infra Verified |
| :--- | :--- | :--- |
| `auth-service` | `AuthPostgresIntegrationTest` | PostgreSQL 14.23 (`scaleflow_auth`) + Flyway |
| `auth-service` | `RedisTokenRevocationIntegrationTest` | Memurai 4.1.2 (`localhost:6379`) multi-instance JTI revocation, TTL expiry, outage fail-closed |
| `inventory-service` | `InventoryPostgresIntegrationTest` | PostgreSQL 14.23 (`scaleflow_inventory`) + `@Version` |
| `inventory-service` | `InventoryRedisCacheIntegrationTest` | Memurai 4.1.2 cache miss/hit/TTL/invalidation + PostgreSQL `outbox_events` |
| `order-service` | `OrderPostgresIntegrationTest` | PostgreSQL 14.23 (`scaleflow_orders`) + constraints |
| `order-service` | `OrderOutboxKafkaIntegrationTest` | PostgreSQL 14.23 + Kafka 4.1.2: atomic rollback, failure backoff + error redaction, stale `PROCESSING` recovery, concurrent two-dispatcher safety |
| `payment-service` | `PaymentPostgresIntegrationTest` | PostgreSQL 14.23 (`scaleflow_payments`) |
| `supplier-service` | `SupplierPostgresIntegrationTest` | PostgreSQL 14.23 (`scaleflow_suppliers`) |
| `shipment-service` | `ShipmentPostgresIntegrationTest` | PostgreSQL 14.23 (`scaleflow_shipments`) |
| `notification-service` | `NotificationPostgresIntegrationTest` | PostgreSQL 14.23 (`scaleflow_notifications`) |
| `notification-service` | `NotificationKafkaIntegrationTest` | Kafka 4.1.2 + PostgreSQL 14.23: 5 E2E notification flows, duplicate `eventId` dedupe, malformed JSON -> `notification.events.dlt` |
| `api-gateway` | `RedisGatewaySecurityIntegrationTest` | Memurai 4.1.2: cross-instance `429` + `Retry-After`, revoked JTI `401`, outage fail-closed `503` |

## 2. Live Multi-Process End-to-End Script
[run-stage8-e2e-and-perf.ps1](file:///D:/capgemini2/scripts/run-stage8-e2e-and-perf.ps1) boots all 8 repackaged Spring Boot JARs (`-Xmx192m`), exercises real business journeys through `http://localhost:8080`, records local latency metrics, and shuts down all temporary JVMs cleanly.
```powershell
cd backend
.\mvnw.cmd package -DskipTests
cd ..
.\scripts\run-stage8-e2e-and-perf.ps1
```
*(Ensure PostgreSQL 14.23 on `5434`, Kafka 4.1.2 on `9092`, and Memurai 4.1.2 on `6379` are running first.)*
