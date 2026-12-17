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

    @Query(value = """
            SELECT es.id
            FROM exam_sessions es
            LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
            WHERE es.status = 'IN_PROGRESS'
              AND es.deadline_at IS NOT NULL
              AND (
                  ((ew.id IS NULL OR COALESCE(ew.allow_offline, FALSE) = FALSE) AND es.deadline_at < :standardCutoff)
                  OR (ew.allow_offline = TRUE AND COALESCE(ew.end_at, es.deadline_at) < :offlineCutoff)
              )
            ORDER BY es.deadline_at ASC
            """, nativeQuery = true)
    List<Long> findExpiredInProgressSessionIds(
            @Param("standardCutoff") OffsetDateTime standardCutoff,
            @Param("offlineCutoff") OffsetDateTime offlineCutoff,
            Pageable pageable
    );

    /**
     * F9 — anti-farm per-user leaderboard aggregate over released sessions.
     * Deduplicates by (user_id, exam_id) taking MAX(COALESCE(raw_score, score, 0)),
     * joins active opted-in users, sorts and limits at the DB level.
     */
    @Query(value = """
            WITH best_per_exam AS (
                SELECT es.user_id,
                       es.exam_id,
                       MAX(COALESCE(es.raw_score, es.score, 0)) AS best_score
                FROM exam_sessions es
                LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
                WHERE es.status IN ('SUBMITTED', 'TIMED_OUT')
                  AND COALESCE(es.raw_score, es.score) IS NOT NULL
                  AND (
                      ew.id IS NULL
                      OR ew.result_policy IN ('IMMEDIATE_FULL', 'IMMEDIATE_SCORE')
                      OR (ew.result_policy = 'MANUAL' AND ew.results_released = TRUE)
                      OR (ew.result_policy IN ('AFTER_WINDOW_SCORE', 'AFTER_WINDOW_FULL') AND ew.end_at IS NOT NULL AND NOW() >= ew.end_at)
                  )
                GROUP BY es.user_id, es.exam_id
            )
            SELECT b.user_id AS "userId",
                   u.full_name AS "fullName",
                   u.avatar_url AS "avatarUrl",
                   COALESCE(SUM(b.best_score), 0) AS "totalScore",
                   COUNT(b.exam_id) AS "examCount"
            FROM best_per_exam b
            JOIN users u ON u.id = b.user_id AND u.leaderboard_opt_in = TRUE AND u.status = 'ACTIVE'
            GROUP BY b.user_id, u.full_name, u.avatar_url
            ORDER BY COALESCE(SUM(b.best_score), 0) DESC, COUNT(b.exam_id) DESC, LOWER(u.full_name) ASC, b.user_id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserScoreAggregate> aggregateScoresByUser(@Param("limit") int limit);

    @Query(value = """
            WITH best_per_exam AS (
                SELECT es.user_id,
                       es.exam_id,
                       MAX(COALESCE(es.raw_score, es.score, 0)) AS best_score
                FROM exam_sessions es
                JOIN exams e ON e.id = es.exam_id
                LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
                WHERE es.status IN ('SUBMITTED', 'TIMED_OUT')
                  AND COALESCE(es.raw_score, es.score) IS NOT NULL
                  AND e.subject_id = :subjectId
                  AND (
                      ew.id IS NULL
                      OR ew.result_policy IN ('IMMEDIATE_FULL', 'IMMEDIATE_SCORE')
                      OR (ew.result_policy = 'MANUAL' AND ew.results_released = TRUE)
                      OR (ew.result_policy IN ('AFTER_WINDOW_SCORE', 'AFTER_WINDOW_FULL') AND ew.end_at IS NOT NULL AND NOW() >= ew.end_at)
                  )
                GROUP BY es.user_id, es.exam_id
            )
            SELECT b.user_id AS "userId",
                   u.full_name AS "fullName",
                   u.avatar_url AS "avatarUrl",
                   COALESCE(SUM(b.best_score), 0) AS "totalScore",
                   COUNT(b.exam_id) AS "examCount"
            FROM best_per_exam b
            JOIN users u ON u.id = b.user_id AND u.leaderboard_opt_in = TRUE AND u.status = 'ACTIVE'
            GROUP BY b.user_id, u.full_name, u.avatar_url
            ORDER BY COALESCE(SUM(b.best_score), 0) DESC, COUNT(b.exam_id) DESC, LOWER(u.full_name) ASC, b.user_id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserScoreAggregate> aggregateScoresByUserAndSubject(
            @Param("subjectId") Long subjectId,
            @Param("limit") int limit
    );

    @Query(value = """
            WITH best_per_exam AS (
                SELECT es.user_id,
                       es.exam_id,
                       MAX(COALESCE(es.raw_score, es.score, 0)) AS best_score
                FROM exam_sessions es
                LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
                WHERE es.status IN ('SUBMITTED', 'TIMED_OUT')
                  AND COALESCE(es.raw_score, es.score) IS NOT NULL
                  AND (
                      ew.id IS NULL
                      OR ew.result_policy IN ('IMMEDIATE_FULL', 'IMMEDIATE_SCORE')
                      OR (ew.result_policy = 'MANUAL' AND ew.results_released = TRUE)
                      OR (ew.result_policy IN ('AFTER_WINDOW_SCORE', 'AFTER_WINDOW_FULL') AND ew.end_at IS NOT NULL AND NOW() >= ew.end_at)
                  )
                GROUP BY es.user_id, es.exam_id
            ),
            ranked AS (
                SELECT b.user_id AS user_id,
                       u.full_name AS full_name,
                       u.avatar_url AS avatar_url,
                       COALESCE(SUM(b.best_score), 0) AS total_score,
                       COUNT(b.exam_id) AS exam_count,
                       ROW_NUMBER() OVER (
                           ORDER BY COALESCE(SUM(b.best_score), 0) DESC,
                                    COUNT(b.exam_id) DESC,
                                    LOWER(u.full_name) ASC,
                                    b.user_id ASC
                       ) AS user_rank
                FROM best_per_exam b
                JOIN users u ON u.id = b.user_id AND u.leaderboard_opt_in = TRUE AND u.status = 'ACTIVE'
                GROUP BY b.user_id, u.full_name, u.avatar_url
            )
            SELECT r.user_id AS "userId",
                   r.full_name AS "fullName",
                   r.avatar_url AS "avatarUrl",
                   r.total_score AS "totalScore",
                   r.exam_count AS "examCount",
                   CAST(r.user_rank AS INT) AS "rank"
            FROM ranked r
            WHERE r.user_id = :userId
            """, nativeQuery = true)
    Optional<UserLeaderboardRank> findUserLeaderboardRank(@Param("userId") Long userId);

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
                                  OR (ew.result_policy = 'AFTER_WINDOW_FULL' AND (ew.end_at IS NULL OR NOW() < ew.end_at))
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
                              OR EXISTS (
                                  SELECT 1
                                  FROM exam_sessions es_done
                                  LEFT JOIN exam_windows ew_done ON ew_done.id = es_done.exam_window_id
                                  WHERE es_done.user_id = :userId
                                    AND es_done.exam_id = e2.id
                                    AND es_done.status IN ('SUBMITTED', 'TIMED_OUT')
                                    AND (
                                        ew_done.id IS NULL
                                        OR ew_done.result_policy = 'IMMEDIATE_FULL'
                                        OR (ew_done.result_policy = 'MANUAL' AND ew_done.results_released = TRUE)
                                        OR (ew_done.result_policy = 'AFTER_WINDOW_FULL' AND ew_done.end_at IS NOT NULL AND NOW() >= ew_done.end_at)
                                    )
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
