package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.SessionAnswer;
import com.vsatcompass.api.repository.projection.TopicStatsProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SessionAnswerRepository extends JpaRepository<SessionAnswer, Long> {

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM SessionAnswer sa WHERE sa.sessionId = :sessionId")
    void deleteBySessionId(@Param("sessionId") Long sessionId);

    @org.springframework.data.jpa.repository.Query("""
            SELECT sa FROM SessionAnswer sa
            WHERE sa.sessionId = :sessionId
            """)
    List<SessionAnswer> findBySessionId(@Param("sessionId") Long sessionId);

    @org.springframework.data.jpa.repository.Query("""
            SELECT sa FROM SessionAnswer sa
            WHERE sa.sessionId = :sessionId AND sa.questionId = :questionId
            """)
    java.util.Optional<SessionAnswer> findBySessionIdAndQuestionId(
            @Param("sessionId") Long sessionId,
            @Param("questionId") Long questionId
    );

    @org.springframework.data.jpa.repository.Query("""
            SELECT COUNT(sa) FROM SessionAnswer sa
            WHERE sa.sessionId = :sessionId
            """)
    long countBySessionId(@Param("sessionId") Long sessionId);

    @Query(value = """
            SELECT t.id AS "topicId",
                   t.name AS "topicName",
                   COUNT(sa.id) AS "totalAttempts",
                   SUM(CASE WHEN sa.is_correct = TRUE THEN 1 ELSE 0 END) AS "correctCount"
            FROM session_answers sa
            JOIN questions q ON q.id = sa.question_id
            JOIN topics t ON t.id = q.topic_id
            JOIN exam_sessions es ON es.id = sa.session_id
            LEFT JOIN exam_windows ew ON ew.id = es.exam_window_id
            WHERE es.user_id = :userId
              AND es.status IN ('SUBMITTED', 'TIMED_OUT')
              AND (
                  ew.id IS NULL
                  OR ew.result_policy IN ('IMMEDIATE_FULL', 'IMMEDIATE_SCORE')
                  OR (ew.result_policy = 'MANUAL' AND ew.results_released = TRUE)
                  OR (ew.result_policy IN ('AFTER_WINDOW_SCORE', 'AFTER_WINDOW_FULL')
                      AND ew.end_at IS NOT NULL AND NOW() >= ew.end_at)
              )
            GROUP BY t.id, t.name, t.display_order
            ORDER BY t.display_order ASC, t.name ASC
            """, nativeQuery = true)
    List<TopicStatsProjection> aggregateTopicStatsByUserId(@Param("userId") Long userId);
}
