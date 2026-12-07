package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.UserExamAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserExamAccessRepository extends JpaRepository<UserExamAccess, Long> {

    Optional<UserExamAccess> findByUserIdAndExamId(Long userId, Long examId);

    List<UserExamAccess> findByUserIdOrderByGrantedAtDesc(Long userId);

    @Query("""
            SELECT uea FROM UserExamAccess uea
            WHERE uea.userId = :userId
              AND uea.revokedAt IS NULL
              AND (uea.expiresAt IS NULL OR uea.expiresAt > :now)
              AND (uea.maxAttempts IS NULL OR uea.usedAttempts < uea.maxAttempts)
            ORDER BY uea.grantedAt DESC
            """)
    List<UserExamAccess> findActiveByUserId(@Param("userId") Long userId, @Param("now") OffsetDateTime now);

    @Query("""
            SELECT uea.examId FROM UserExamAccess uea
            WHERE uea.userId = :userId
              AND uea.revokedAt IS NULL
              AND (uea.expiresAt IS NULL OR uea.expiresAt > :now)
              AND (uea.maxAttempts IS NULL OR uea.usedAttempts < uea.maxAttempts)
            """)
    List<Long> findActiveExamIdsByUserId(@Param("userId") Long userId, @Param("now") OffsetDateTime now);

    @Query("""
            SELECT CASE WHEN COUNT(uea) > 0 THEN TRUE ELSE FALSE END
            FROM UserExamAccess uea
            WHERE uea.userId = :userId
              AND uea.examId = :examId
              AND uea.revokedAt IS NULL
              AND (uea.expiresAt IS NULL OR uea.expiresAt > :now)
              AND (uea.maxAttempts IS NULL OR uea.usedAttempts < uea.maxAttempts)
            """)
    boolean hasActiveAccess(
            @Param("userId") Long userId,
            @Param("examId") Long examId,
            @Param("now") OffsetDateTime now);

    @Query("""
            SELECT CASE WHEN COUNT(uea) > 0 THEN TRUE ELSE FALSE END
            FROM UserExamAccess uea
            WHERE uea.userId = :userId
              AND uea.revokedAt IS NULL
              AND (uea.expiresAt IS NULL OR uea.expiresAt > :now)
              AND (uea.maxAttempts IS NULL OR uea.usedAttempts < uea.maxAttempts)
            """)
    boolean hasAnyActiveEntitlement(@Param("userId") Long userId, @Param("now") OffsetDateTime now);

    @Modifying
    @Query("""
            UPDATE UserExamAccess uea
            SET uea.usedAttempts = uea.usedAttempts + 1
            WHERE uea.userId = :userId
              AND uea.examId = :examId
              AND uea.revokedAt IS NULL
              AND (uea.expiresAt IS NULL OR uea.expiresAt > :now)
              AND (uea.maxAttempts IS NULL OR uea.usedAttempts < uea.maxAttempts)
            """)
    int incrementUsedAttemptsIfAllowed(
            @Param("userId") Long userId,
            @Param("examId") Long examId,
            @Param("now") OffsetDateTime now);
}
