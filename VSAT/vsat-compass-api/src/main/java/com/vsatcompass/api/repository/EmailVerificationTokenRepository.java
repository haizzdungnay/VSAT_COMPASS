package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.EmailVerificationToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM EmailVerificationToken t
            WHERE t.userId = :userId
              AND t.usedAt IS NULL
            ORDER BY t.createdAt DESC
            """)
    List<EmailVerificationToken> findActiveByUserIdForUpdate(@Param("userId") Long userId);

    Optional<EmailVerificationToken> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndCreatedAtAfter(Long userId, OffsetDateTime since);

    @Modifying
    @Query("UPDATE EmailVerificationToken t SET t.usedAt = :now WHERE t.userId = :userId AND t.usedAt IS NULL")
    int invalidateAllUnusedByUserId(@Param("userId") Long userId, @Param("now") OffsetDateTime now);

    @Modifying
    @Query("DELETE FROM EmailVerificationToken t WHERE t.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM EmailVerificationToken t WHERE t.expiresAt < :cutoff OR (t.usedAt IS NOT NULL AND t.createdAt < :usedCutoff)")
    int deleteExpiredOrOldUsed(
            @Param("cutoff") OffsetDateTime cutoff,
            @Param("usedCutoff") OffsetDateTime usedCutoff);
}
