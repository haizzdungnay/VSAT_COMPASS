package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long>,
        org.springframework.data.jpa.repository.JpaSpecificationExecutor<Question> {

    Optional<Question> findByQuestionCode(String questionCode);

    Page<Question> findByCreatedByOrderByUpdatedAtDesc(Long createdBy, Pageable pageable);

    Page<Question> findByCreatedByAndStatusOrderByUpdatedAtDesc(Long createdBy, QuestionStatus status, Pageable pageable);

    Page<Question> findAllByOrderByUpdatedAtDesc(Pageable pageable);

    Page<Question> findByStatusOrderByUpdatedAtDesc(QuestionStatus status, Pageable pageable);

    long countByStatus(QuestionStatus status);

    List<Question> findBySubjectIdAndQuestionTypeAndStatusInOrderByIdAsc(
            Long subjectId,
            com.vsatcompass.api.entity.enums.QuestionType questionType,
            Collection<QuestionStatus> statuses);

    @Query("""
            select q from Question q
            where q.status in :statuses
              and q.difficulty = :difficulty
              and (:subtopicId is null or q.subtopicId = :subtopicId)
              and (:topicId is null or q.topicId = :topicId)
            order by q.updatedAt desc, q.id desc
            """)
    List<Question> findPracticeQuestions(
            @Param("subtopicId") Long subtopicId,
            @Param("topicId") Long topicId,
            @Param("difficulty") Difficulty difficulty,
            @Param("statuses") Collection<QuestionStatus> statuses,
            Pageable pageable);

    @Query(value = """
            SELECT q.*
            FROM questions q
            WHERE CAST(q.status AS TEXT) IN (:statuses)
              AND CAST(q.difficulty AS TEXT) = :difficulty
              AND (CAST(:subtopicId AS BIGINT) IS NULL OR q.subtopic_id = CAST(:subtopicId AS BIGINT))
              AND (CAST(:topicId AS BIGINT) IS NULL OR q.topic_id = CAST(:topicId AS BIGINT))
              AND NOT EXISTS (
                  SELECT 1
                  FROM exam_sessions es
                  JOIN exam_questions eq ON eq.exam_id = es.exam_id AND eq.question_id = q.id
                  LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
                  WHERE es.user_id = :userId
                    AND (
                        es.status = 'IN_PROGRESS'
                        OR (
                            es.status IN ('SUBMITTED', 'TIMED_OUT')
                            AND ew.id IS NOT NULL
                            AND (
                                ew.result_policy IN ('IMMEDIATE_SCORE', 'AFTER_WINDOW_SCORE')
                                OR (ew.result_policy = 'MANUAL' AND ew.results_released = FALSE)
                                OR (ew.result_policy = 'AFTER_WINDOW_FULL' AND ew.end_at IS NOT NULL AND NOW() < ew.end_at)
                            )
                        )
                    )
              )
              AND NOT EXISTS (
                  SELECT 1
                  FROM exam_questions eq
                  JOIN exam_windows ew ON ew.exam_id = eq.exam_id
                  WHERE eq.question_id = q.id
                    AND ew.mode = 'SCHEDULED_MOCK'
                    AND (
                        ew.result_policy IN ('IMMEDIATE_SCORE', 'AFTER_WINDOW_SCORE')
                        OR (ew.result_policy = 'MANUAL' AND ew.results_released = FALSE)
                        OR (ew.result_policy = 'AFTER_WINDOW_FULL' AND (ew.end_at IS NULL OR NOW() < ew.end_at))
                        OR (
                            ew.result_policy = 'IMMEDIATE_FULL'
                            AND (ew.end_at IS NULL OR NOW() < ew.end_at)
                            AND NOT EXISTS (
                                SELECT 1 FROM exam_windows ew_p
                                WHERE ew_p.exam_id = eq.exam_id AND ew_p.mode = 'PRACTICE'
                            )
                        )
                    )
              )
              AND NOT (
                  EXISTS (
                      SELECT 1
                      FROM exam_questions eq
                      JOIN exams e ON e.id = eq.exam_id
                      WHERE eq.question_id = q.id
                        AND (e.status <> 'PUBLISHED' OR e.pricing_type <> 'FREE')
                  )
                  AND NOT EXISTS (
                      SELECT 1
                      FROM exam_questions eq2
                      JOIN exams e2 ON e2.id = eq2.exam_id
                      WHERE eq2.question_id = q.id
                        AND e2.status = 'PUBLISHED'
                        AND (
                            e2.pricing_type = 'FREE'
                            OR EXISTS (
                                SELECT 1
                                FROM user_exam_access uea
                                WHERE uea.user_id = :userId
                                  AND uea.exam_id = e2.id
                                  AND uea.revoked_at IS NULL
                                  AND (uea.expires_at IS NULL OR uea.expires_at > NOW())
                                  AND (uea.max_attempts IS NULL OR uea.used_attempts < uea.max_attempts)
                            )
                        )
                  )
              )
              AND NOT EXISTS (
                  SELECT 1
                  FROM question_groups qg
                  WHERE qg.id = q.question_group_id
                    AND qg.audio_object_key IS NOT NULL
                    AND TRIM(qg.audio_object_key) <> ''
              )
            ORDER BY q.updated_at DESC, q.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Question> findAccessiblePracticeQuestionsForUser(
            @Param("userId") Long userId,
            @Param("subtopicId") Long subtopicId,
            @Param("topicId") Long topicId,
            @Param("difficulty") String difficulty,
            @Param("statuses") Collection<String> statuses,
            @Param("limit") int limit);
}
