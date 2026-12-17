-- V24: Audit logs enum expansion, commerce audit hardening, and composite performance indexes

-- 1. Extend audit_action enum safely with commercial & security events
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'GRANT_ACCESS';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'REVOKE_ACCESS';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'APPROVE_TX';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'REJECT_TX';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'RELEASE_RESULTS';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'DELETE_ACCOUNT';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'PASSWORD_RESET';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'PASSWORD_CHANGE';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'PACKAGE_CREATE';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'PACKAGE_UPDATE';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'LOGIN_FAILED';
ALTER TYPE audit_action ADD VALUE IF NOT EXISTS 'MEDIA_UPLOAD';

-- 2. Helpful composite indexes for leaderboard anti-farm queries and audit log browsing
CREATE INDEX IF NOT EXISTS idx_exam_sessions_user_exam_status
    ON exam_sessions (user_id, exam_id, status);

CREATE INDEX IF NOT EXISTS idx_audit_logs_created_at
    ON audit_logs (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_audit_logs_actor_created
    ON audit_logs (user_id, created_at DESC);

-- 3. Preserve actual received transfer amount (VND) for over/underpayment audit evidence
ALTER TABLE transactions
    ADD COLUMN IF NOT EXISTS received_amount BIGINT;
