CREATE TABLE accounts.outbox_events
(
    event_id      UUID PRIMARY KEY,
    event_type    VARCHAR(100) NOT NULL,
    aggregate_id  VARCHAR(100) NOT NULL,
    payload       JSONB        NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempts      INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    next_retry_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at  TIMESTAMPTZ,
    last_error    TEXT,

    CONSTRAINT chk_outbox_status
        CHECK (status IN ('PENDING', 'PROCESSED', 'FAILED')),

    CONSTRAINT chk_outbox_attempts
        CHECK (attempts >= 0)
);

CREATE INDEX idx_outbox_pending
    ON accounts.outbox_events (next_retry_at, created_at)
    WHERE status = 'PENDING';