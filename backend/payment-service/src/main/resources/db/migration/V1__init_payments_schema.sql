CREATE TABLE payments (
    id UUID PRIMARY KEY,
    payment_reference VARCHAR(64) NOT NULL UNIQUE,
    order_id UUID NOT NULL,
    user_id UUID NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    status VARCHAR(32) NOT NULL CHECK (status IN (
        'INITIATED', 'PROCESSING', 'SUCCEEDED', 'FAILED', 'REFUNDED', 'PARTIALLY_REFUNDED'
    )),
    payment_method VARCHAR(32) NOT NULL CHECK (payment_method IN (
        'SIMULATED_CARD', 'SIMULATED_UPI', 'SIMULATED_BANK_TRANSFER'
    )),
    provider_reference VARCHAR(128),
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    failure_reason VARCHAR(500),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_payments_user_idempotency UNIQUE (user_id, idempotency_key)
);

CREATE INDEX idx_payments_order_id ON payments (order_id);
CREATE INDEX idx_payments_user_created ON payments (user_id, created_at DESC);

CREATE TABLE payment_transactions (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    transaction_type VARCHAR(32) NOT NULL CHECK (transaction_type IN ('CHARGE', 'REFUND')),
    transaction_status VARCHAR(32) NOT NULL CHECK (transaction_status IN ('INITIATED', 'SUCCEEDED', 'FAILED')),
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    provider_response VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_payment_tx_payment_id ON payment_transactions (payment_id, created_at ASC);

CREATE TABLE refunds (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    refund_reference VARCHAR(64) NOT NULL UNIQUE,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    status VARCHAR(32) NOT NULL CHECK (status IN ('SUCCEEDED', 'FAILED')),
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    reason VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_refunds_payment_idempotency UNIQUE (payment_id, idempotency_key)
);

CREATE INDEX idx_refunds_payment_id ON refunds (payment_id);
