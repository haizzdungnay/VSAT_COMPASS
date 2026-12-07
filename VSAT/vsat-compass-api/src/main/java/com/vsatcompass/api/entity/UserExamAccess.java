package com.vsatcompass.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "user_exam_access",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "exam_id"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserExamAccess {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Column(name = "package_id")
    private Long packageId;

    @Column(name = "granted_by")
    private Long grantedBy;

    @Builder.Default
    @Column(name = "granted_at", nullable = false)
    private OffsetDateTime grantedAt = OffsetDateTime.now();

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "max_attempts")
    private Integer maxAttempts;

    @Builder.Default
    @Column(name = "used_attempts", nullable = false)
    private Integer usedAttempts = 0;

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;
}
