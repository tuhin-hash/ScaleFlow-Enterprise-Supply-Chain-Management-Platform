# ScaleFlow — Stage 8 Security Review

**Baseline:** Commit `2b70cc7` (`security(stage-8): harden authentication and authorization`)

## 1. Controls Audited & Verified
- **Password Security**: BCrypt (cost factor `12`) in `auth-service`; raw passwords and refresh tokens are never persisted or logged.
- **JWT Lifecycle & Claim Hardening**:
  - `auth-service` (`JwtService`) signs HS256 JWTs with `jti`, `sub`, `email`, `roles`, `iss=scaleflow-auth`, `aud=scaleflow-api`, `typ=access`, `iat`, `exp`.
  - Both `auth-service` (`JwtService`, `JwtAuthenticationFilter`) and `api-gateway` (`JwtValidationFilter`) enforce signature, expiration, `iss`, `aud`, non-blank `sub`, and non-blank `roles`.
- **Refresh Token Rotation & Reuse Containment**:
  - Opaque 48-byte CSPRNG tokens stored as SHA-256 hashes in `scaleflow_auth.refresh_tokens`.
  - `AuthService.refresh(...)` rotates tokens and runs with `@Transactional(noRollbackFor = InvalidTokenException.class)`: if an already-revoked refresh token is replayed, **all active refresh tokens for that user are revoked** (`revokeAllActiveForUser`) and a `TOKEN_REFRESH_REUSE` audit record is committed before returning HTTP `401`.
- **Distributed JWT Revocation (Redis)**:
  - Stores only `scaleflow:jwt:revoked:<jti>` (never raw tokens) with TTL aligned to remaining token lifetime.
  - Both `auth-service` and `api-gateway` **fail closed (`503 Service Unavailable`)** when Redis is unreachable.
- **RBAC, Ownership & IDOR Prevention**:
  - Method-level `@PreAuthorize` across all controllers; customer ownership derived strictly from verified JWT `sub` claim (never client-supplied user IDs).
  - `api-gateway` strips client-spoofed `X-User-Id` and `X-User-Roles` headers before injecting verified claims.
  - Management endpoints `/actuator/metrics/**` and `/actuator/gateway/**` require `ROLE_ADMIN`.
- **Input Validation & Header Injection Protection**:
  - Strict DTO `jakarta.validation` constraints + centralized `GlobalExceptionHandler` (handles `IllegalArgumentException`, malformed JSON, missing headers, type mismatches without stack traces).
  - `SortValidator` enforces per-endpoint allowlists across all 6 paginated controllers (`Product`, `Order`, `Shipment`, `PurchaseOrder`, `Supplier`, `Notification`), returning HTTP `400` on unknown fields.
  - `CorrelationIdFilter` and Gateway filter sanitize `X-Correlation-Id` against `^[a-zA-Z0-9._-]{1,64}$` (blocking CRLF log injection) and attach per-hop `X-Request-Id`.
- **Defensive HTTP Security Headers**: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy: camera=(), microphone=(), geolocation=()`, and `Cache-Control: no-store` on `/api/**`.
- **Rate Limiting**: Atomic Redis Lua (`INCR` + `PEXPIRE`) limits on `/api/v1/auth/login` (`10/60s`), `/register` (`10/60s`), `/refresh` (`20/60s`), and default `/api/v1/**` (`120/60s`). Auth buckets default to fail-closed (`503`).
- **Payment Simulation Safety**: Only safe method labels (`SIMULATED_CARD`, `SIMULATED_UPI`, `SIMULATED_BANK_TRANSFER`); no PAN/CVV/bank data accepted or logged.
- **Redis Serialization Safety**: `inventory-service` uses typed `Jackson2JsonRedisSerializer` (no polymorphic default typing).

## 2. Known Security Limitations (Local Dev)
- Local dev uses HTTP (no TLS termination) and `HS256` symmetric JWT signing; production should deploy TLS 1.3 and consider asymmetric `RS256`/`ES256` keys with key rotation (`kid`).
- `RedisRateLimitFilter` trusts `X-Forwarded-For` when present; production deployments must ensure only a trusted reverse proxy sets/overwrites `X-Forwarded-For` (or bind client keying directly to proxy-validated headers).
- Swagger UI / OpenAPI endpoints are left open for developer ergonomics; restrict or disable in production environments.
