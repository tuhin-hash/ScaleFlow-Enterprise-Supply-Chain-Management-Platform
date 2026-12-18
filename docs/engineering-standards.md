# ScaleFlow – Engineering Standards

## 1. Consistent API Response Format
All REST endpoints return `ApiResponse<T>` (`success`, `data`, `error`, `timestamp`, `correlationId`, `path`). Raw exceptions or unformatted maps are prohibited.

## 2. Input Validation
- Use `jakarta.validation` annotations (`@NotNull`, `@NotBlank`, `@Email`, `@Positive`, `@Size`) on all request DTOs.
- Annotate controller parameters with `@Valid`.
- Validation failures are caught centrally and mapped to `400 Bad Request` with structured field-level error details.

## 3. Centralized Exception Handling
- Each service registers a `@RestControllerAdvice` extending/using the shared `GlobalExceptionHandler` from `common-core`.
- Domain exceptions (`ResourceNotFoundException`, `InsufficientStockException`, `DuplicateResourceException`, `InvalidStateTransitionException`) map deterministically to HTTP `404`, `409`, `400`, etc.
- Unhandled exceptions return `500 Internal Server Error` with a generic message and `correlationId`; stack traces are logged server-side only, never exposed to clients.

## 4. Structured Logging
- Use SLF4J (`@Slf4j`) with JSON-structured output via Logback (`backend/config/logback-spring.xml`).
- Every log entry includes `timestamp`, `level`, `service`, `correlationId`, `traceId` (MDC), and `message`.
- **Never** log passwords, JWTs, API keys, or PII.

## 5. Database Migration Strategy
- Flyway manages all schema changes (`V1__init.sql`, `V2__...`).
- `spring.jpa.hibernate.ddl-auto=validate` ensures JPA entities match migrations without auto-DDL mutations.

## 6. Unit & Integration Testing Standards
- **Unit Tests**: JUnit 5 + Mockito (`*Test.java`). Fast, isolated, no external network/DB dependencies.
- **Integration Tests**: `@SpringBootTest` + `MockMvc` / `WebTestClient` (`*IT.java` / `*IntegrationTest.java`), using H2 in PostgreSQL compatibility mode or a dedicated test database on local PostgreSQL 14 (no Docker required).
- **Build & Cache Discipline**: Backend tests run via `backend\mvnw.cmd test` with dependencies stored in `D:\.m2`; frontend tests run with npm cache at `D:\npm-cache`.
- No feature is considered complete or verified until its relevant tests are executed and observed passing.

## 7. Secret Management
- Secrets are injected via environment variables (`.env` locally, excluded by `.gitignore`).
- No hardcoded credentials or signing keys in `application*.yml` or source files.
