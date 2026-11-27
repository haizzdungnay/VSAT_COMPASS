-- 0018: Seed all 8 V-SAT subjects, backfill blueprint scoring profiles, and link exams.blueprint_id

-- 1. Seed missing V-SAT 2026 subjects (MATH & ENG already seeded in V0)
INSERT INTO subjects (code, name, description, is_active, display_order) VALUES
    ('PHY',  'Vật lí',   'Vật lí V-SAT',   TRUE, 3),
    ('CHEM', 'Hóa học',  'Hóa học V-SAT',  TRUE, 4),
    ('BIO',  'Sinh học', 'Sinh học V-SAT', TRUE, 5),
    ('HIS',  'Lịch sử',  'Lịch sử V-SAT',  TRUE, 6),
    ('GEO',  'Địa lí',   'Địa lí V-SAT',   TRUE, 7),
    ('LIT',  'Ngữ văn',  'Ngữ văn V-SAT',  TRUE, 8)
ON CONFLICT (code) DO NOTHING;

-- 2. Backfill any exam_blueprints missing scoring_profile_id (V17 looked up nonexistent VSAT_2026_DEFAULT)
UPDATE exam_blueprints
SET scoring_profile_id = (
    SELECT id FROM scoring_profiles WHERE code = 'VSAT_2026_DRAFT_SPEC_150' LIMIT 1
)
WHERE scoring_profile_id IS NULL
  AND EXISTS (SELECT 1 FROM scoring_profiles WHERE code = 'VSAT_2026_DRAFT_SPEC_150');

-- 3. Seed default V-SAT 2026 blueprints for any subject missing one
INSERT INTO exam_blueprints (code, name, subject_id, scoring_profile_id, total_questions, max_raw_score, version)
SELECT
    'VSAT_2026_BP_' || s.code,
    'Ma trận chuẩn V-SAT 2026 - ' || s.name,
    s.id,
    (SELECT id FROM scoring_profiles WHERE code = 'VSAT_2026_DRAFT_SPEC_150' LIMIT 1),
    25,
    150.00,
    1
FROM subjects s
WHERE NOT EXISTS (SELECT 1 FROM exam_blueprints bp WHERE bp.subject_id = s.id)
ON CONFLICT (code) DO NOTHING;

-- 4. Track blueprint_id on exams for in-use delete protection (VF-E05)
ALTER TABLE exams
    ADD COLUMN IF NOT EXISTS blueprint_id BIGINT REFERENCES exam_blueprints(id);
CREATE INDEX IF NOT EXISTS idx_exams_blueprint ON exams(blueprint_id);
