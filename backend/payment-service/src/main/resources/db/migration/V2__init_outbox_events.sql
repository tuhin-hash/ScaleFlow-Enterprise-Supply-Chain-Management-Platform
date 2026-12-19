CREATE TABLE outbox_events (
    id              UUID         PRIMARY KEY,
    event_id        UUID         NOT NULL UNIQUE,
    topic           VARCHAR(100) NOT NULL,
    event_type      VARCHAR(100) NOT NULL,
    event_version   VARCHAR(16)  NOT NULL,
    aggregate_id    VARCHAR(100) NOT NULL,
    aggregate_type  VARCHAR(64)  NOT NULL,
    producer        VARCHAR(64)  NOT NULL,
    correlation_id  VARCHAR(100),
    causation_id    VARCHAR(100),
    payload         TEXT         NOT NULL,
    status          VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED')),
    retry_count     INT          NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    max_retries     INT          NOT NULL DEFAULT 5 CHECK (max_retries > 0),
    next_attempt_at TIMESTAMP WITH TIME ZONE  NOT NULL,
    locked_at       TIMESTAMP WITH TIME ZONE,
    locked_by       VARCHAR(100),
    created_at      TIMESTAMP WITH TIME ZONE  NOT NULL,
    published_at    TIMESTAMP WITH TIME ZONE,
    last_error      VARCHAR(500)
);

CREATE INDEX idx_outbox_dispatch ON outbox_events (status, next_attempt_at, created_at);
CREATE INDEX idx_outbox_locked_at ON outbox_events (status, locked_at);
