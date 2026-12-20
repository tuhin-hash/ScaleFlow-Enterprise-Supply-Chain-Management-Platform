# ScaleFlow — Demo Walkthrough & Capgemini Interview Guide

## 1. End-to-End Architecture

```mermaid
flowchart LR
  UI["React 18 + Three.js 3D SPA (:5173)"] --> GW["Spring Cloud Gateway (:8080)\nJWT + Redis Rate Limit + Revocation"]
  GW --> AUTH["Auth Service (:8081)\nBCrypt + Refresh Rotation"]
  GW --> INV["Inventory Service (:8082)\n@Version Stock + Redis Cache"]
  GW --> ORD["Order Service (:8083)\nSaga Orchestrator"]
  GW --> PAY["Payment Simulation (:8084)\nIdempotent Charge/Refund"]
  GW --> SUP["Supplier & PO Service (:8085)"]
  GW --> SHP["Shipment Service (:8086)\nInbound & Customer Freight"]
  GW --> NTF["Notification Service (:8087)\nInbox & Templates"]

  ORD -->|REST| INV
  ORD -->|REST| PAY
  SHP -->|REST| INV
  SHP -->|REST| ORD
  SHP -->|REST| SUP

  INV & ORD & PAY & SUP & SHP -->|Transactional Outbox| K["Apache Kafka 4.1.2 KRaft (:9092)"]
  K -->|notification-service group| NTF
  GW & AUTH & INV <--> R["Memurai / Redis 7.2.5 (:6379)"]
  AUTH & INV & ORD & PAY & SUP & SHP & NTF --> PG[("PostgreSQL 14.23 (:5434)\n7 Isolated Databases")]
```

---

## 2. Live 5-Minute Demo Walkthrough

1. **Cinematic 3D Landing (`/`)**:
   - Orbit the procedural 3D Logistics Core 360°, scroll down to show GSAP ScrollTrigger camera motion and the Global Supply Chain 3D globe preview, and point out the honest sample-node banner before login.
2. **Zero-Trust Auth (`/login` or `/register`)**:
   - Register or sign in as `ADMIN` (show the interactive 3D security cube and the 7 RBAC roles). Highlight `API Gateway: UP` in the top bar.
3. **Command Centre (`/dashboard`)**:
   - Show animated KPI counters, live Recharts analytics, and the interactive 3D Global Supply Chain Globe populated with real PostgreSQL warehouses and suppliers.
4. **3D Warehouse Digital Twin (`/warehouses`) & Stock Pod (`/inventory`)**:
   - Select a warehouse facility, orbit the 3D floor, click a rack bay to inspect live available/reserved stock and reorder thresholds, and adjust stock (`@Version` optimistic locking).
5. **Order Saga & Payment Simulation (`/orders` & `/payments`)**:
   - Place a `SUCCESS` order (server-side pricing + inventory reservation + simulated payment -> `CONFIRMED`), then place a `DECLINED` order to demonstrate automatic inventory compensation (`FAILED`), and inspect the transaction audit trail / partial refund on `/payments`.
6. **Supplier, PO & 3D Shipment Corridor (`/suppliers`, `/purchase-orders`, `/shipments`)**:
   - Advance a shipment along the 3D milestone highway (`CREATED` -> `DELIVERED`) and show real-time status history.
7. **Kafka Notifications & 3D Quality Settings (`/notifications`, `/profile`)**:
   - Show notifications delivered asynchronously via Kafka outbox (`processed_notification_events` dedupe), toggle 3D quality tier (`auto`/`low`) and `Reduced Motion Mode`, then click **Sign Out & Revoke JWT** (Redis JTI blacklist).

---

## 3. Capgemini Interview Talking Points

- **Why 8 microservices instead of a monolith?** Each bounded context (`auth`, `inventory`, `order`, `payment`, `supplier`, `shipment`, `notification`) owns its own PostgreSQL schema and scales independently behind `api-gateway`.
- **How do you prevent overselling under concurrency without distributed 2PC?** `inventory-service` uses JPA `@Version` optimistic locking directly against PostgreSQL (never reading Redis cache for reservation decisions).
- **How do you handle distributed failures in Order Creation?** `order-service` runs an orchestration Saga: local `PENDING` commit -> remote inventory reservation -> remote simulated payment -> `CONFIRMED`, or idempotent stock release compensation -> `FAILED`. Remote HTTP calls never hold open DB transactions.
- **How do you guarantee events reach Kafka reliably?** Per-service `outbox_events` tables (`Propagation.MANDATORY`) persist domain events in the same ACID transaction as business state, dispatched asynchronously with atomic `PROCESSING` claims, exponential backoff, and consumer deduplication (`at-least-once` delivery).
- **How is security enforced?** Gateway strips spoofed headers, enforces `iss`/`aud`/`typ` JWT claims, checks Redis JTI revocation **fail-closed (`503`)**, enforces atomic Lua rate limits (`429`), and `auth-service` detects refresh-token replay (`revokeAllActiveForUser`).
- **How does the 3D UI stay fast on ordinary laptops?** Lazy-loaded chunks, procedural Three.js geometry (zero heavy `.glb` downloads), adaptive DPR, `IntersectionObserver` + tab-visibility `frameloop="demand"` pausing, `prefers-reduced-motion` support, and a non-WebGL `Fallback2D` view.
