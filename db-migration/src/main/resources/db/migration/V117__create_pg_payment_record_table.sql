CREATE TABLE IF NOT EXISTS payment.pg_payment_record (
    id            UUID         NOT NULL,
    payment_key   VARCHAR(200) NOT NULL,
    order_id      VARCHAR(100) NOT NULL,
    call_type     VARCHAR(30)  NOT NULL,
    http_status   INT          NOT NULL,
    response_body JSONB        NOT NULL,
    recorded_at   TIMESTAMP    NOT NULL,
    CONSTRAINT pk_pg_payment_record PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_pg_payment_record_payment_key
    ON payment.pg_payment_record (payment_key);

CREATE INDEX IF NOT EXISTS idx_pg_payment_record_order_id
    ON payment.pg_payment_record (order_id);
