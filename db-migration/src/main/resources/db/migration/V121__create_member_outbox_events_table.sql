CREATE TABLE member.outbox_events (
    id UUID PRIMARY KEY,
    topic VARCHAR(200) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(255) NOT NULL,
    trace_id VARCHAR(255),
    payload TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_error_message VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMP,
    processing_started_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_member_outbox_events_status_created_at
    ON member.outbox_events (status, created_at);
