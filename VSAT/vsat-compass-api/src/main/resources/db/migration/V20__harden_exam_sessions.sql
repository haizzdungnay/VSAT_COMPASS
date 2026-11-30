-- Harden exam_sessions with deadline tracking and optimistic locking
ALTER TABLE exam_sessions
    ADD COLUMN IF NOT EXISTS deadline_at TIMESTAMPTZ;

ALTER TABLE exam_sessions
    ADD COLUMN IF NOT EXISTS lock_version BIGINT NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_exam_sessions_status_deadline
    ON exam_sessions (status, deadline_at);
