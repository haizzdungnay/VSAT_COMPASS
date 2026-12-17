-- V25: Payment webhook event deduplication table (prevents split-payment retry double-counting)

CREATE TABLE IF NOT EXISTS payment_webhook_events (
    id BIGSERIAL PRIMARY KEY,
    provider VARCHAR(30) NOT NULL,
    provider_tx_id VARCHAR(120) NOT NULL,
    transaction_id BIGINT REFERENCES transactions(id) ON DELETE SET NULL,
    amount_vnd BIGINT NOT NULL DEFAULT 0,
    raw_payload TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payment_webhook_events_provider_tx UNIQUE (provider, provider_tx_id)
);

CREATE INDEX IF NOT EXISTS idx_payment_webhook_events_tx
    ON payment_webhook_events(transaction_id);
