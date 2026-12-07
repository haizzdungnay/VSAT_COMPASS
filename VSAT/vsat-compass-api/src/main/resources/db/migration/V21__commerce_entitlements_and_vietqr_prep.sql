-- MON-1: Extend commerce schema for entitlements, package quotas, and VietQR transaction prep
ALTER TYPE transaction_status ADD VALUE IF NOT EXISTS 'EXPIRED';
ALTER TYPE transaction_status ADD VALUE IF NOT EXISTS 'MANUAL_REVIEW';

ALTER TABLE transactions
    ALTER COLUMN balance_before SET DEFAULT 0,
    ALTER COLUMN balance_after SET DEFAULT 0,
    ADD COLUMN IF NOT EXISTS expires_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS paid_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS provider VARCHAR(30),
    ADD COLUMN IF NOT EXISTS provider_tx_id VARCHAR(120),
    ADD COLUMN IF NOT EXISTS raw_payload TEXT;

CREATE UNIQUE INDEX IF NOT EXISTS uq_transactions_provider_tx_id
    ON transactions (provider, provider_tx_id)
    WHERE provider_tx_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_transactions_status_created
    ON transactions (status, created_at DESC);

ALTER TABLE user_exam_access
    ADD COLUMN IF NOT EXISTS package_id BIGINT REFERENCES packages(id),
    ADD COLUMN IF NOT EXISTS granted_by BIGINT REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS revoked_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_user_exam_access_user_exam
    ON user_exam_access (user_id, exam_id);

ALTER TABLE packages
    ADD COLUMN IF NOT EXISTS ai_daily_quota INT;
