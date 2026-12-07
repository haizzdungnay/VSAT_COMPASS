package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.ExamSession;
import com.vsatcompass.api.entity.enums.SessionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExamSessionRepository extends JpaRepository<ExamSession, Long>, JpaSpecificationExecutor<ExamSession> {

    Optional<ExamSession> findByIdAndUserId(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT es FROM ExamSession es WHERE es.id = :id")
    Optional<ExamSession> findByIdForUpdate(@Param("id") Long id);

    @Query(value = """
            SELECT CASE
                WHEN pg_advisory_xact_lock(
                    CAST(hashtext('vsat_session_start:' || CAST(:userId AS TEXT) || ':' || CAST(:examWindowId AS TEXT)) AS BIGINT)
                ) IS NULL THEN 1 ELSE 1 END
            """, nativeQuery = true)
    Integer acquireUserWindowStartLock(@Param("userId") Long userId, @Param("examWindowId") Long examWindowId);

    long countByExamWindowIdAndStatus(Long examWindowId, SessionStatus status);

    boolean existsByExamWindowId(Long examWindowId);

    long countByUserIdAndExamWindowId(Long userId, Long examWindowId);

    boolean existsByExamId(Long examId);

    long countByExamId(Long examId);

    @Query("SELECT s.examWindowId AS windowId, s.status AS status, COUNT(s) AS count FROM ExamSession s WHERE s.examWindowId IN :windowIds GROUP BY s.examWindowId, s.status")
    List<WindowSessionCount> countSessionsByWindowIds(@Param("windowIds") List<Long> windowIds);

    long countByStatusAndSubmittedAtBetween(
            SessionStatus status,
            OffsetDateTime start,
            OffsetDateTime end
    );

    @Query("""
            SELECT COUNT(s) FROM ExamSession s
            WHERE s.status = :status
              AND s.submittedAt >= :dayStart
              AND s.submittedAt < :dayEnd
            """)
    long countSubmittedOnDay(
            @Param("status") SessionStatus status,
            @Param("dayStart") OffsetDateTime dayStart,
            @Param("dayEnd") OffsetDateTime dayEnd
    );

    /**
     * F9 — per-user aggregate over submitted sessions.
     * Returns {@code [userId, totalScore, examCount]} for everyone who has
     * submitted at least one session. {@code totalScore} sums {@code score}
     * (V-SAT points; null rows are skipped). {@code examCount} counts the
     * sessions that contributed to the sum.
     *
     * The leaderboard service filters by {@code leaderboard_opt_in = true}
     * (kept on the users table to keep this query simple + indexable).
     */
    @Query(value = """
            SELECT es.user_id AS "userId",
                   COALESCE(SUM(es.score), 0) AS "totalScore",
                   COUNT(es.id) AS "examCount"
            FROM exam_sessions es
            LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
            WHERE es.status = 'SUBMITTED'
              AND es.score IS NOT NULL
              AND (
                  ew.id IS NULL
                  OR ew.result_policy IN ('IMMEDIATE_FULL', 'IMMEDIATE_SCORE')
                  OR (ew.result_policy = 'MANUAL' AND ew.results_released = TRUE)
                  OR (ew.result_policy IN ('AFTER_WINDOW_SCORE', 'AFTER_WINDOW_FULL') AND ew.end_at IS NOT NULL AND NOW() >= ew.end_at)
              )
            GROUP BY es.user_id
            """, nativeQuery = true)
    List<UserScoreAggregate> aggregateScoresByUser();

    @Query(value = """
            SELECT es.user_id AS "userId",
                   COALESCE(SUM(es.score), 0) AS "totalScore",
                   COUNT(es.id) AS "examCount"
            FROM exam_sessions es
            JOIN exams e ON e.id = es.exam_id
            LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
            WHERE es.status = 'SUBMITTED'
              AND es.score IS NOT NULL
              AND e.subject_id = :subjectId
              AND (
                  ew.id IS NULL
                  OR ew.result_policy IN ('IMMEDIATE_FULL', 'IMMEDIATE_SCORE')
                  OR (ew.result_policy = 'MANUAL' AND ew.results_released = TRUE)
                  OR (ew.result_policy IN ('AFTER_WINDOW_SCORE', 'AFTER_WINDOW_FULL') AND ew.end_at IS NOT NULL AND NOW() >= ew.end_at)
              )
            GROUP BY es.user_id
            """, nativeQuery = true)
    List<UserScoreAggregate> aggregateScoresByUserAndSubject(
            @Param("subjectId") Long subjectId,
            Pageable pageable
    );

    @Query(value = """
            SELECT (
                EXISTS (
                    SELECT 1
                    FROM exam_sessions es
                    JOIN exam_questions eq ON eq.exam_id = es.exam_id AND eq.question_id = :questionId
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
                OR EXISTS (
                    SELECT 1
                    FROM exam_questions eq
                    JOIN exam_windows ew ON ew.exam_id = eq.exam_id
                    WHERE eq.question_id = :questionId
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
                OR (
                    EXISTS (
                        SELECT 1
                        FROM exam_questions eq
                        JOIN exams e ON e.id = eq.exam_id
                        WHERE eq.question_id = :questionId
                          AND (e.status <> 'PUBLISHED' OR e.pricing_type <> 'FREE')
                    )
                    AND NOT EXISTS (
                        SELECT 1
                        FROM exam_questions eq2
                        JOIN exams e2 ON e2.id = eq2.exam_id
                        WHERE eq2.question_id = :questionId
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
            )
            """, nativeQuery = true)
    boolean isQuestionLockedForUser(
            @Param("userId") Long userId,
            @Param("questionId") Long questionId
    );
}
