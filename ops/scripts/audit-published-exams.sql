-- Read-only audit of all PUBLISHED exams against V-SAT 2026 rules.
-- Does NOT modify or hide any rows.

WITH exam_stats AS (
    SELECT
        e.id,
        e.exam_code,
        e.title,
        s.code AS subject_code,
        e.question_count,
        e.duration_minutes,
        e.scoring_profile_id,
        sp.code AS scoring_profile_code,
        COUNT(eq.id) AS actual_question_count,
        COUNT(*) FILTER (WHERE q.question_type = 'TRUE_FALSE') AS tf_count,
        COUNT(*) FILTER (WHERE q.question_type = 'SINGLE_CHOICE') AS sc_count,
        COUNT(*) FILTER (WHERE q.question_type = 'MATCHING') AS match_count,
        COUNT(*) FILTER (WHERE q.question_type = 'SHORT_ANSWER') AS sa_count,
        COALESCE(SUM(COALESCE(eq.max_raw_score, 6.00)), 0) AS total_raw_score,
        COUNT(*) FILTER (WHERE q.subject_id <> e.subject_id) AS cross_subject_count,
        COUNT(*) FILTER (WHERE q.status NOT IN ('APPROVED', 'PUBLISHED')) AS unapproved_count,
        (SELECT COUNT(*) FROM exam_sections es WHERE es.exam_id = e.id) AS section_count,
        STRING_AGG(
            CASE q.question_type::text
                WHEN 'TRUE_FALSE' THEN '1'
                WHEN 'SINGLE_CHOICE' THEN '2'
                WHEN 'MATCHING' THEN '3'
                WHEN 'SHORT_ANSWER' THEN '4'
                ELSE '9'
            END,
            '' ORDER BY eq.question_order
        ) AS part_order_seq
    FROM exams e
    LEFT JOIN subjects s ON s.id = e.subject_id
    LEFT JOIN scoring_profiles sp ON sp.id = e.scoring_profile_id
    LEFT JOIN exam_questions eq ON eq.exam_id = e.id
    LEFT JOIN questions q ON q.id = eq.question_id
    WHERE e.status = 'PUBLISHED'
    GROUP BY e.id, e.exam_code, e.title, s.code, e.question_count, e.duration_minutes, e.scoring_profile_id, sp.code
)
SELECT
    id,
    exam_code,
    subject_code,
    actual_question_count,
    tf_count || '/' || sc_count || '/' || match_count || '/' || sa_count AS mix,
    total_raw_score,
    duration_minutes,
    scoring_profile_code,
    section_count,
    ARRAY_REMOVE(ARRAY[
        CASE WHEN question_count <> 25 OR actual_question_count <> 25 THEN 'VF_COUNT' END,
        CASE WHEN tf_count <> 9 OR sc_count <> 6 OR match_count <> 5 OR sa_count <> 5 THEN 'VF_MIX' END,
        CASE WHEN part_order_seq IS NULL OR part_order_seq !~ '^1{9}2{6}3{5}4{5}$' THEN 'VF_ORDER' END,
        CASE WHEN total_raw_score <> 150.00 THEN 'VF_TOTAL' END,
        CASE WHEN duration_minutes <> CASE WHEN UPPER(COALESCE(subject_code, '')) IN ('MATH', 'LIT') THEN 90 ELSE 60 END THEN 'VF_DURATION' END,
        CASE WHEN scoring_profile_id IS NULL OR scoring_profile_code IS NULL THEN 'VF_PROFILE' END,
        CASE WHEN cross_subject_count > 0 THEN 'VF_SUBJECT' END,
        CASE WHEN unapproved_count > 0 THEN 'VF_STATUS' END,
        CASE WHEN section_count <> 4 THEN 'MISSING_SECTIONS' END
    ], NULL) AS violations
FROM exam_stats
ORDER BY id;
