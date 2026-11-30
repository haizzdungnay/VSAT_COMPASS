-- Support manual result release toggle on exam_windows (ResultReleasePolicy.MANUAL)
ALTER TABLE exam_windows
    ADD COLUMN IF NOT EXISTS results_released BOOLEAN NOT NULL DEFAULT FALSE;

-- Link exam_sessions to assigned ExamVariant (from V7 exam_variants)
ALTER TABLE exam_sessions
    ADD COLUMN IF NOT EXISTS variant_id BIGINT REFERENCES exam_variants(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_exam_sessions_variant ON exam_sessions(variant_id);
