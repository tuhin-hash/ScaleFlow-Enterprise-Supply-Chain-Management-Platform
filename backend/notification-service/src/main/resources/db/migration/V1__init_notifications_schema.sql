CREATE TABLE notification_templates (
    id UUID PRIMARY KEY,
    template_code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    channel VARCHAR(16) NOT NULL CHECK (channel IN ('IN_APP', 'EMAIL')),
    subject_template VARCHAR(255) NOT NULL,
    body_template TEXT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL,
    recipient_email VARCHAR(255),
    notification_type VARCHAR(64) NOT NULL,
    channel VARCHAR(16) NOT NULL CHECK (channel IN ('IN_APP', 'EMAIL')),
    template_id UUID REFERENCES notification_templates(id),
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED', 'READ')),
    reference_type VARCHAR(64),
    reference_id UUID,
    idempotency_key VARCHAR(128) NOT NULL,
    retry_count INT NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    max_retries INT NOT NULL DEFAULT 3 CHECK (max_retries >= 0),
    last_error VARCHAR(500),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    sent_at TIMESTAMP WITH TIME ZONE,
    read_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_notifications_recipient_idem UNIQUE (recipient_id, channel, idempotency_key)
);

CREATE INDEX idx_notifications_recipient_status ON notifications (recipient_id, status, created_at DESC);
CREATE INDEX idx_notifications_status_retry ON notifications (status, retry_count);

CREATE TABLE processed_notification_events (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(64) NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL
);
