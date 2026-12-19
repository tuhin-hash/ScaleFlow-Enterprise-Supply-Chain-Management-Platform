# ScaleFlow – Database Design & Data Ownership

## 1. Database-per-Service Strategy

ScaleFlow uses the local **PostgreSQL 14** instance (`localhost:5434`) with strict **database-per-service isolation**. Each stateful microservice owns its own dedicated database (and credentials in production), ensuring zero cross-service table joins and independent schema evolution.

| Service | PostgreSQL Database | Owns |
| :--- | :--- | :--- |
| `auth-service` | `scaleflow_auth` | Users, roles, refresh token metadata |
| `inventory-service` | `scaleflow_inventory` | Products, warehouses, stock levels, stock reservations, outbox |
| `order-service` | `scaleflow_orders` | Orders, order items, saga state, outbox, processed events |
| `payment-service` | `scaleflow_payments` | Payment transactions, idempotency records, outbox, processed events |
| `shipment-service` | `scaleflow_shipments` | Suppliers, shipments, tracking events, outbox, processed events |
| `notification-service` | `scaleflow_notifications` | Notification logs, delivery status, processed events |
| `api-gateway` | *Stateless* | Uses Redis only for rate limiting |

---

## 2. Migration Strategy (Flyway)
- **Tool**: Flyway (`org.flywaydb:flyway-core` + `flyway-database-postgresql`).
- **Location**: `src/main/resources/db/migration/V{version}__{description}.sql` inside each service.
- **Hibernate Setting**: `spring.jpa.hibernate.ddl-auto=validate` in all environments so Hibernate verifies entity mappings against Flyway-managed schemas rather than mutating tables automatically.
- **Zero-Downtime Discipline**: Migrations are append-only (`V1__...`, `V2__...`); existing applied migrations are never edited after commit.

---

## 3. Core Schemas by Service

### 3.1 `scaleflow_auth` (`auth-service`)
- `users`: `id (UUID PK)`, `email (UNIQUE)`, `password_hash`, `full_name`, `role`, `enabled`, `created_at`, `updated_at`
- `refresh_tokens`: `id (UUID PK)`, `user_id (FK)`, `token_hash (UNIQUE)`, `expires_at`, `revoked`, `created_at`
- `auth_audit_logs`: `id (UUID PK)`, `user_id`, `email`, `event_type`, `success`, `details`, `correlation_id`, `occurred_at`

### 3.2 `scaleflow_inventory` (`inventory-service`)
- `categories`: `id (UUID PK)`, `code (UNIQUE)`, `name`, `description`, `created_at`
- `products`: `id (UUID PK)`, `sku (UNIQUE)`, `name`, `description`, `category_id (FK -> categories)`, `unit_price (NUMERIC(12,2))`, `active`, `created_at`, `updated_at`
- `warehouses`: `id (UUID PK)`, `code (UNIQUE)`, `name`, `location`, `active`, `created_at`
- `inventory_items`: `id (UUID PK)`, `product_id (FK)`, `warehouse_id (FK)`, `available_qty (INT >= 0)`, `reserved_qty (INT >= 0)`, `reorder_threshold (INT >= 0)`, `version (BIGINT)` — **optimistic lock column** (`@Version`), `updated_at`, `UNIQUE(product_id, warehouse_id)`
- `stock_reservations`: `id (UUID PK)`, `order_id (UUID)`, `product_id (FK)`, `warehouse_id (FK)`, `quantity (INT > 0)`, `status (RESERVED | RELEASED | COMMITTED)`, `expires_at`, `created_at`, `updated_at`

### 3.3 `scaleflow_orders` (`order-service`)
- `orders`: `id (UUID PK)`, `order_number (UNIQUE)`, `user_id (UUID)`, `status (PENDING | CONFIRMED | CANCELLED | FAILED)`, `subtotal (NUMERIC(12,2))`, `total_amount (NUMERIC(12,2))`, `currency (CHAR(3))`, `idempotency_key`, `request_hash`, `failure_reason`, `compensation_required (BOOLEAN)`, `version (BIGINT)`, `created_at`, `updated_at`, `UNIQUE(user_id, idempotency_key)`
- `order_items`: `id (UUID PK)`, `order_id (FK -> orders)`, `product_id (UUID)`, `warehouse_id (UUID)`, `sku_snapshot`, `product_name_snapshot`, `unit_price (NUMERIC(12,2))`, `quantity (INT)`, `line_total (NUMERIC(12,2))`, `reservation_id (UUID)`
- `order_status_history`: `id (UUID PK)`, `order_id (FK -> orders)`, `previous_status`, `new_status`, `reason`, `created_at`

### 3.4 `scaleflow_payments` (`payment-service`)
- `payments`: `id (UUID PK)`, `payment_reference (UNIQUE)`, `order_id (UUID)`, `user_id (UUID)`, `amount (NUMERIC(12,2))`, `currency (CHAR(3))`, `status (INITIATED | PROCESSING | SUCCEEDED | FAILED | REFUNDED | PARTIALLY_REFUNDED)`, `payment_method (SIMULATED_CARD | SIMULATED_UPI | SIMULATED_BANK_TRANSFER)`, `provider_reference`, `idempotency_key`, `request_hash`, `failure_reason`, `version (BIGINT)`, `created_at`, `updated_at`, `UNIQUE(user_id, idempotency_key)`
- `payment_transactions`: `id (UUID PK)`, `payment_id (FK -> payments)`, `transaction_type (CHARGE | REFUND)`, `transaction_status (INITIATED | SUCCEEDED | FAILED)`, `amount (NUMERIC(12,2))`, `provider_response`, `created_at`
- `refunds`: `id (UUID PK)`, `payment_id (FK -> payments)`, `refund_reference (UNIQUE)`, `amount (NUMERIC(12,2))`, `status (SUCCEEDED | FAILED)`, `idempotency_key`, `request_hash`, `reason`, `created_at`, `updated_at`, `UNIQUE(payment_id, idempotency_key)`

### 3.5 `scaleflow_suppliers` (`supplier-service`) & `scaleflow_shipments` (`shipment-service`)
- **`scaleflow_suppliers`**:
  - `suppliers`: `id (UUID PK)`, `supplier_code (UNIQUE)`, `company_name`, `contact_person`, `email`, `phone`, `address`, `city`, `state`, `country`, `postal_code`, `status (ACTIVE | INACTIVE | SUSPENDED)`, `created_at`, `updated_at`
  - `supplier_products`: `id (UUID PK)`, `supplier_id (FK -> suppliers)`, `product_id (UUID)`, `supplier_sku`, `unit_cost (NUMERIC(12,2))`, `minimum_order_quantity`, `lead_time_days`, `availability_status`, `created_at`, `UNIQUE(supplier_id, product_id)`
  - `purchase_orders`, `purchase_order_items`, `purchase_order_status_history`
- **`scaleflow_shipments`**:
  - `shipments`: `id (UUID PK)`, `shipment_number (UNIQUE)`, `order_id (UUID)`, `customer_id (UUID)`, `purchase_order_id (UUID)`, `shipment_type (CUSTOMER_ORDER | SUPPLIER_INBOUND)`, `origin_address`, `destination_address`, `carrier_name`, `tracking_number (UNIQUE)`, `status`, `estimated_delivery_date`, `actual_delivery_date`, `version (BIGINT)`, `created_at`, `updated_at`
  - `shipment_tracking_events`: `id (UUID PK)`, `shipment_id (FK -> shipments)`, `previous_status`, `new_status`, `location`, `description`, `event_timestamp`
  - `shipment_receipt_records`: `id (UUID PK)`, `shipment_id (FK -> shipments)`, `purchase_order_id`, `warehouse_id`, `idempotency_key`, `status (PENDING_INVENTORY | COMPLETED | FAILED)`, `failure_reason`, `items_summary`, `UNIQUE(shipment_id, idempotency_key)`

### 3.6 `scaleflow_notifications` (`notification-service`)
- `notification_templates`: `id (UUID PK)`, `template_code (UNIQUE)`, `name`, `channel (IN_APP | EMAIL)`, `subject_template`, `body_template`, `active`, `created_at`, `updated_at`
- `notifications`: `id (UUID PK)`, `recipient_id (UUID)`, `recipient_email`, `notification_type`, `channel (IN_APP | EMAIL)`, `template_id (FK -> notification_templates)`, `title`, `message`, `status (PENDING | PROCESSING | SENT | FAILED | READ)`, `reference_type`, `reference_id`, `idempotency_key`, `retry_count (INT)`, `max_retries (INT)`, `last_error`, `created_at`, `updated_at`, `sent_at`, `read_at`, `UNIQUE(recipient_id, channel, idempotency_key)`
- `processed_notification_events`: `event_id (UUID PK)`, `event_type`, `processed_at`

---

## 4. Transaction Boundaries, Outbox & Concurrency Control
1. **Per-Service Transactional Outbox (`outbox_events`)**: Added via Flyway in `inventory-service` (`V2`), `order-service` (`V3`), `payment-service` (`V2`), `supplier-service` (`V2`), and `shipment-service` (`V2`). No shared central outbox database exists.
   - Columns: `id (UUID PK)`, `event_id (UUID UNIQUE)`, `topic`, `event_type`, `event_version`, `aggregate_id`, `aggregate_type`, `producer`, `correlation_id`, `causation_id`, `payload (TEXT)`, `status (PENDING | PROCESSING | PUBLISHED | FAILED)`, `retry_count`, `max_retries`, `next_attempt_at`, `locked_at`, `locked_by`, `created_at`, `published_at`, `last_error`.
   - Indexes: `idx_outbox_dispatch (status, next_attempt_at, created_at)` and `idx_outbox_locked_at (status, locked_at)`.
   - `OutboxService.enqueue(...)` uses `Propagation.MANDATORY`, guaranteeing the business row update and outbox row commit or roll back atomically in the same PostgreSQL ACID transaction. `OutboxDispatcher` claims records via an atomic conditional `UPDATE` and publishes to Kafka **outside** any DB transaction (**at-least-once delivery**).
   - `auth-service` keeps `auth_audit_logs` in PostgreSQL rather than using the business-event outbox so audit logs remain decoupled from domain event topics.
2. **Optimistic Locking**: `inventory_items.version` and `orders.version` prevent lost updates during concurrent stock reservations or status transitions. Cached inventory values are **never** used to authorize reservations.
3. **Idempotency Constraint**: `payments.idempotency_key` (`UNIQUE`), `notifications (recipient_id, channel, idempotency_key)` (`UNIQUE`), and `processed_notification_events.event_id` (`PK`) prevent duplicate charges or duplicate notifications on at-least-once redelivery.
