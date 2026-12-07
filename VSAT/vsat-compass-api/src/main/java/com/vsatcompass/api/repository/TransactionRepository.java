package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.Transaction;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.entity.enums.TransactionType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByTransactionCode(String transactionCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.transactionCode = :code")
    Optional<Transaction> findByTransactionCodeForUpdate(@Param("code") String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.id = :id")
    Optional<Transaction> findByIdForUpdate(@Param("id") Long id);

    Optional<Transaction> findFirstByUserIdAndExamIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
            Long userId,
            Long examId,
            TransactionStatus status,
            OffsetDateTime now);

    Optional<Transaction> findFirstByUserIdAndPackageIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
            Long userId,
            Long packageId,
            TransactionStatus status,
            OffsetDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Transaction t
            SET t.status = :expiredStatus,
                t.updatedAt = :now
            WHERE t.status = :pendingStatus
              AND t.expiresAt IS NOT NULL
              AND t.expiresAt <= :now
            """)
    int expireOverduePendingTransactions(
            @Param("pendingStatus") TransactionStatus pendingStatus,
            @Param("expiredStatus") TransactionStatus expiredStatus,
            @Param("now") OffsetDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Transaction t
            SET t.status = :expiredStatus,
                t.updatedAt = :now
            WHERE t.id = :id
              AND t.status = :pendingStatus
              AND t.expiresAt IS NOT NULL
              AND t.expiresAt <= :now
            """)
    int expireOverduePendingTransactionById(
            @Param("id") Long id,
            @Param("pendingStatus") TransactionStatus pendingStatus,
            @Param("expiredStatus") TransactionStatus expiredStatus,
            @Param("now") OffsetDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Transaction t
            SET t.status = :expiredStatus,
                t.updatedAt = :now
            WHERE t.id = :id
              AND t.status = :pendingStatus
            """)
    int expirePendingTransactionById(
            @Param("id") Long id,
            @Param("pendingStatus") TransactionStatus pendingStatus,
            @Param("expiredStatus") TransactionStatus expiredStatus,
            @Param("now") OffsetDateTime now);

    boolean existsByProviderAndProviderTxId(String provider, String providerTxId);

    Page<Transaction> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Page<Transaction> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<Transaction> findByStatusOrderByCreatedAtDesc(TransactionStatus status, Pageable pageable);

    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM Transaction t
            WHERE t.status = :status
              AND t.transactionType = :type
              AND COALESCE(t.paidAt, t.createdAt) >= :start
              AND COALESCE(t.paidAt, t.createdAt) < :end
            """)
    BigDecimal sumAmountByStatusAndTypeBetween(
            @Param("status") TransactionStatus status,
            @Param("type") TransactionType type,
            @Param("start") OffsetDateTime start,
            @Param("end") OffsetDateTime end);
}
