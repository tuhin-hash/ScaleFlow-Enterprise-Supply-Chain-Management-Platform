# ScaleFlow — Stage 8 Local Performance Baseline Report

**Date:** 2026-12-19  
**Test Harness:** [run-stage8-e2e-and-perf.ps1](file:///D:/capgemini2/scripts/run-stage8-e2e-and-perf.ps1)  
**Environment:** Windows 11 laptop, `15.34 GB` RAM (`6.78 GB` free before launch), Java 21 (`D:\Java\jdk-21`), 8 concurrent Spring Boot `3.4.3` JARs (`-Xmx192m` each), PostgreSQL `14.23` (`localhost:5434`), Apache Kafka `4.1.2` KRaft (`localhost:9092`), Memurai Developer `4.1.2` (`localhost:6379`).  
**Request Path:** Sequential PowerShell `Invoke-RestMethod` client -> `api-gateway` (`:8080`, Redis rate limit + JWT `iss`/`aud`/revocation check) -> downstream service -> PostgreSQL / Memurai.

## 1. Measured Results (0 Errors Across All 195 Requests)

| Endpoint | Iterations | Avg Latency | p95 Latency | Throughput | Errors | Notes |
| :--- | ---: | ---: | ---: | ---: | ---: | :--- |
| `GET /actuator/health` (Gateway) | 40 | `7.3 ms` | `8.6 ms` | `132.3 req/s` | 0 | Local WebFlux health handler |
| `POST /api/v1/auth/login` (BCrypt) | 15 | `265.2 ms` | `287.5 ms` | `3.8 req/s` | 0 | Intentional CPU cost of BCrypt (cost `12`) |
| `GET /api/v1/products/{id}` (Redis warm) | 50 | `14.2 ms` | `15.3 ms` | `70.5 req/s` | 0 | Gateway + Redis rate-limit/JTI + Memurai cache hit |
| `GET /api/v1/products?page=0&size=20` | 30 | `19.4 ms` | `23.1 ms` | `51.5 req/s` | 0 | PostgreSQL paginated query via Gateway |
| `GET /api/v1/inventory/{id}` | 30 | `13.5 ms` | `27.9 ms` | `74.3 req/s` | 0 | Display summary read via Gateway |
| `GET /api/v1/notifications?page=0&size=20` | 30 | `18.8 ms` | `22.2 ms` | `53.3 req/s` | 0 | PostgreSQL recipient inbox query via Gateway |

## 2. Observations & Bottlenecks
- **Login Latency (`265.2 ms` avg)**: Dominated intentionally by BCrypt cost factor `12` (`auth-service`). In high-scale production, scale `auth-service` horizontally with sufficient CPU allocation while keeping strict rate limiting on `/api/v1/auth/login`.
- **Single-Threaded Client Ceiling**: Because PowerShell `Invoke-RestMethod` executed sequentially (1 connection at a time, including HTTP/client overhead on Windows), throughput figures represent **single-client latency-bound baselines**, not maximum multi-user server capacity.
- **No Comparative "Before" Numbers**: This is the first live 8-process HTTP baseline for ScaleFlow; no fabricated prior comparison is claimed.
- **Order Creation / Outbox Dispatch**: End-to-end order Saga (`E2E-3`..`E2E-5`) and Kafka notification delivery (`E2E-8`, 9 notifications delivered within the `6s` settle window with `2s` outbox polling) succeeded with `0` failures.

## 3. Production Recommendations
- Run multi-threaded load tests (e.g., k6 or Gatling from a separate machine) before production launch.
- Tune HikariCP pool sizes and Tomcat/Netty worker threads per workload profile, and benchmark with TLS termination enabled.

---

## 4. Stage 10.5 Concurrent Benchmark & Resource Usage (2026-12-20)

Executed with PowerShell `RunspacePool` concurrent workers against the full 8-service stack + PostgreSQL `14.23` + Kafka `4.1.2` + Memurai `4.1.2` running simultaneously on the same Windows 11 laptop (`15.34 GB` RAM):

| Endpoint | Concurrency | Requests | Throughput | Avg Latency | p95 Latency | Error Rate |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| `GET /actuator/health` (Gateway) | 16 | 160 | `205.9 req/s` | `19.7 ms` | `56.4 ms` | `0.0%` (`0/160`) |
| `GET /api/v1/products/{id}` (Redis warm) | 8 | 60 | `97.5 req/s` | `57.8 ms` | `97.3 ms` | `0.0%` (`0/60`) |
| `GET /api/v1/inventory/{id}` | 8 | 40 | `105.2 req/s` | `38.8 ms` | `71.1 ms` | `0.0%` (`0/40`) |

### Observed Host Resource Footprint
- **Java processes (`9` total: 8 microservices `-Xmx192m` + Kafka KRaft `-Xmx1G`)**: `3,424.5 MB` RSS
- **Memurai Developer (`redis_version: 7.2.5`)**: `29.2 MB` RSS
- **PostgreSQL `14.23`**: `1,228.7 MB` RSS
- **Host Free RAM during concurrent load**: `1.68 GB`

> **Benchmark vs Production Capacity**: These numbers reflect **single-laptop co-hosted local development** (client, Gateway, 7 microservices, Kafka, Redis, and PostgreSQL sharing one CPU and memory bus, without TLS). Production capacity must be measured on dedicated multi-node infrastructure with horizontal scaling and external load generators.
