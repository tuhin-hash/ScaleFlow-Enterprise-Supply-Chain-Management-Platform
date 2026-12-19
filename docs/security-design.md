# ScaleFlow – Security Design & Secret Management

## 1. Authentication Architecture (JWT + Caffeine / Future Redis)

- **Password Storage**: Passwords are hashed using **BCrypt** (cost factor 12) in `auth-service`. Plaintext passwords are never logged or persisted.
- **Access Tokens**: Short-lived signed **JWT** (`HS256`, 15-minute TTL) containing `sub` (userId), `email`, `roles`, `jti` (unique token ID), `iat`, and `exp`.
- **Refresh Tokens**: Cryptographically random opaque tokens (7-day TTL), stored hashed in `scaleflow_auth.refresh_tokens` for rotation and revocation.
- **Logout / Distributed Revocation (Stage 7)**: On logout, the refresh token is revoked (hashed) in PostgreSQL and the access token's `jti` (never the raw JWT) is stored in Redis (`scaleflow:jwt:revoked:<jti>`) with TTL matching the token's remaining lifetime. Both `auth-service` (`TokenRevocationService`) and `api-gateway` (`JwtValidationFilter`) check Redis on protected requests and **fail closed with HTTP `503 Service Unavailable`** if Redis is unreachable (never silently accepting potentially revoked tokens). Caffeine fallback is restricted to isolated unit tests (`scaleflow.redis.enabled=false`).

---

## 2. Authorization & RBAC Matrix

Role-based access control is enforced at the API Gateway (coarse-grained route protection) and at each microservice via Spring Security `@PreAuthorize` (fine-grained method security).

| Role | Capabilities |
| :--- | :--- |
| `ADMIN` | Full platform access across auth, inventory, orders, payments, suppliers, POs, and shipments |
| `PROCUREMENT_MANAGER` / `PROCUREMENT_OFFICER` | Manage suppliers, supplier catalogues, purchase orders, and initiate inbound shipments |
| `WAREHOUSE_MANAGER` | Manage products/warehouses, adjust inventory, process inbound delivery receipts, and advance shipments |
| `SUPPLIER` | Acknowledge purchase orders |
| `SUPPORT` | Read-only access to shipment tracking, notification template administration, and notification retry operations |
| `CUSTOMER` | Browse catalog, place/cancel own orders, manage own payments, view own customer shipments, and read/mark own in-app notifications |

---

## 3. Gateway-to-Service Identity Propagation
1. Client sends `Authorization: Bearer <jwt>` to `api-gateway`.
2. Gateway validates signature, expiration, and revocation status.
3. Gateway strips any client-spoofed internal headers and injects:
   - `X-User-Id`
   - `X-User-Roles`
   - `X-Correlation-Id`
4. Downstream services also validate service-level security context and enforce ownership checks (e.g., a `CUSTOMER` can only read their own orders).

---

## 4. Input Validation & Hardening
- **Request Validation**: All DTOs use `jakarta.validation` constraints (`@NotBlank`, `@Email`, `@Positive`, `@Size`, `@Valid`) with a centralized `@RestControllerAdvice` returning sanitized field errors without stack traces.
- **CORS**: Restricted at `api-gateway` to configured frontend origins (e.g., `http://localhost:5173` in local dev).
- **Distributed Rate Limiting (Stage 7)**: `api-gateway` (`RedisRateLimitFilter`) enforces atomic Redis Lua (`INCR` + `PEXPIRE`) limits returning **HTTP `429 Too Many Requests`** with `Retry-After`, `X-RateLimit-Limit`, and `X-RateLimit-Remaining` headers: login (`10/60s`), register (`10/60s`), refresh (`20/60s`), default (`120/60s`). Auth routes default to fail-closed (`503`) on Redis outage; general routes default to fail-open with warning logs (both configurable).
- **SQL Injection Prevention**: Parameterized JPA/Hibernate queries only; no string-concatenated native SQL.
- **Payment Simulation Safety**: `payment-service` accepts only safe method labels (`SIMULATED_CARD`, `SIMULATED_UPI`, `SIMULATED_BANK_TRANSFER`) and never stores or logs card numbers, CVVs, or banking credentials. Ownership is enforced from the verified JWT `sub` claim.
- **Notification & Template Safety**: `notification-service` derives recipient identity strictly from the verified JWT `sub` claim (preventing IDOR on personal notifications and read-marking), restricts `/internal/**` endpoints to `ADMIN`/`PROCUREMENT_MANAGER`/`WAREHOUSE_MANAGER`/`SUPPORT`, restricts `/templates/**` to `ADMIN`/`SUPPORT`, uses literal `{{variable}}` substitution without code/SpEL evaluation, and never logs simulated email body content.

---

## 5. Secret Management Rules
1. **No Secrets in Git**: `.env`, private keys, passwords, and API tokens are strictly excluded via `.gitignore`.
2. **`.env.example` Template**: Only placeholder/example values are committed in `.env.example`.
3. **Environment Injection**: Services read secrets exclusively from environment variables (`SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET`, etc.).
4. **Log Redaction**: Authorization headers, JWTs, and passwords are never written to application logs.
