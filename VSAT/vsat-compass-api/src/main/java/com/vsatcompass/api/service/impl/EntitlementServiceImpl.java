package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.AdminGrantAccessRequest;
import com.vsatcompass.api.dto.response.TransactionResponse;
import com.vsatcompass.api.dto.response.UserExamAccessResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamPackage;
import com.vsatcompass.api.entity.PackageExam;
import com.vsatcompass.api.entity.Transaction;
import com.vsatcompass.api.entity.UserExamAccess;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.entity.enums.TransactionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamPackageRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.PackageExamRepository;
import com.vsatcompass.api.repository.TransactionRepository;
import com.vsatcompass.api.repository.UserExamAccessRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.AuditLogService;
import com.vsatcompass.api.service.EntitlementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EntitlementServiceImpl implements EntitlementService {

    private final UserExamAccessRepository userExamAccessRepository;
    private final TransactionRepository transactionRepository;
    private final ExamRepository examRepository;
    private final ExamPackageRepository examPackageRepository;
    private final PackageExamRepository packageExamRepository;
    private final UserRepository userRepository;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Override
    public boolean hasExamAccess(Long userId, Exam exam) {
        if (exam == null) {
            return false;
        }
        if (exam.getPricingType() == null || exam.getPricingType() == ExamPricingType.FREE) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        return userExamAccessRepository.hasActiveAccess(userId, exam.getId(), OffsetDateTime.now());
    }

    @Override
    public Set<Long> getAccessibleExamIds(Long userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        return new LinkedHashSet<>(userExamAccessRepository.findActiveExamIdsByUserId(userId, OffsetDateTime.now()));
    }

    @Override
    public boolean isVipUser(Long userId) {
        if (userId == null) {
            return false;
        }
        return userExamAccessRepository.hasAnyActiveEntitlement(userId, OffsetDateTime.now());
    }

    @Override
    public Integer getActiveAiDailyQuota(Long userId) {
        if (userId == null) {
            return null;
        }
        return userExamAccessRepository.findMaxActiveAiDailyQuota(userId, OffsetDateTime.now());
    }

    @Override
    @Transactional
    public void consumeExamAccessIfPaid(Long userId, Exam exam) {
        if (exam == null || exam.getPricingType() == null || exam.getPricingType() == ExamPricingType.FREE) {
            return;
        }
        if (userId == null) {
            throw AppException.forbidden("Đề thi yêu cầu mua quyền truy cập");
        }
        int updated = userExamAccessRepository.incrementUsedAttemptsIfAllowed(
                userId, exam.getId(), OffsetDateTime.now());
        if (updated == 0) {
            throw AppException.forbidden("Bạn chưa có quyền truy cập hoặc đã hết lượt thi cho đề này");
        }
    }

    @Override
    @Transactional
    public UserExamAccessResponse grantExamAccess(
            Long userId,
            Long examId,
            Long transactionId,
            Long packageId,
            Long grantedBy,
            Integer durationDays,
            Integer maxAttempts) {
        Exam exam = examRepository.findById(examId)
                .orElseThrow(() -> AppException.notFound("Exam", examId));

        OffsetDateTime now = OffsetDateTime.now();
        // Serialize concurrent first-time or update grants for the same (userId, examId)
        userExamAccessRepository.acquireUserExamGrantLock(userId, examId);

        Optional<UserExamAccess> existingOpt = findAccessForUpdate(userId, examId);
        UserExamAccess access = existingOpt
                .map(existing -> updateExistingAccess(existing, transactionId, packageId, grantedBy, durationDays, maxAttempts, now))
                .orElseGet(() -> UserExamAccess.builder()
                        .userId(userId)
                        .examId(examId)
                        .transactionId(transactionId)
                        .packageId(packageId)
                        .grantedBy(grantedBy)
                        .grantedAt(now)
                        .expiresAt(durationDays != null ? now.plusDays(durationDays) : null)
                        .maxAttempts(maxAttempts)
                        .usedAttempts(0)
                        .revokedAt(null)
                        .build());

        try {
            UserExamAccess saved = userExamAccessRepository.save(access);
            userExamAccessRepository.flush();
            return toAccessResponse(saved, exam, now);
        } catch (DataIntegrityViolationException ex) {
            log.warn("Concurrent user_exam_access upsert for userId={} examId={}, retrying update: {}",
                    userId, examId, ex.getMessage());
            UserExamAccess concurrentExisting = findAccessForUpdate(userId, examId)
                    .orElseThrow(() -> ex);
            updateExistingAccess(concurrentExisting, transactionId, packageId, grantedBy, durationDays, maxAttempts, now);
            UserExamAccess saved = userExamAccessRepository.save(concurrentExisting);
            userExamAccessRepository.flush();
            return toAccessResponse(saved, exam, now);
        }
    }

    private Optional<UserExamAccess> findAccessForUpdate(Long userId, Long examId) {
        Optional<UserExamAccess> locked = userExamAccessRepository.findByUserIdAndExamIdForUpdate(userId, examId);
        if (locked != null && locked.isPresent()) {
            return locked;
        }
        Optional<UserExamAccess> plain = userExamAccessRepository.findByUserIdAndExamId(userId, examId);
        return plain != null ? plain : Optional.empty();
    }

    @Override
    @Transactional
    public List<UserExamAccessResponse> grantPackageAccess(
            Long userId,
            Long packageId,
            Long transactionId,
            Long grantedBy,
            Integer overrideDurationDays,
            Integer overrideMaxAttempts) {
        ExamPackage examPackage = examPackageRepository.findById(packageId)
                .orElseThrow(() -> AppException.notFound("ExamPackage", packageId));

        List<PackageExam> mappings = packageExamRepository.findByPackageId(packageId);
        if (mappings.isEmpty()) {
            throw AppException.validationFailed("Package " + packageId + " has no exams assigned");
        }

        // Deterministic lock ordering (examId ASC) prevents cross-package advisory lock deadlocks
        List<PackageExam> orderedMappings = mappings.stream()
                .sorted(Comparator.comparing(PackageExam::getExamId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        Integer effectiveDuration = overrideDurationDays != null
                ? overrideDurationDays
                : examPackage.getDurationDays();

        List<UserExamAccessResponse> granted = new ArrayList<>(orderedMappings.size());
        for (PackageExam mapping : orderedMappings) {
            granted.add(grantExamAccess(
                    userId,
                    mapping.getExamId(),
                    transactionId,
                    packageId,
                    grantedBy,
                    effectiveDuration,
                    overrideMaxAttempts));
        }
        return granted;
    }

    @Override
    @Transactional
    public List<UserExamAccessResponse> adminManualGrant(Long adminUserId, AdminGrantAccessRequest req) {
        if (userRepository.findById(req.getUserId()).isEmpty()) {
            throw AppException.notFound("User", req.getUserId());
        }

        boolean hasExam = req.getExamId() != null;
        boolean hasPackage = req.getPackageId() != null;
        if (hasExam == hasPackage) {
            throw AppException.validationFailed("Provide exactly one of examId or packageId");
        }

        if (hasExam && !examRepository.existsById(req.getExamId())) {
            throw AppException.notFound("Exam", req.getExamId());
        }
        if (hasPackage && !examPackageRepository.existsById(req.getPackageId())) {
            throw AppException.notFound("ExamPackage", req.getPackageId());
        }

        OffsetDateTime now = OffsetDateTime.now();
        BigDecimal amount = req.getAmount() != null ? req.getAmount() : BigDecimal.ZERO;
        String note = (req.getNote() != null && !req.getNote().isBlank())
                ? req.getNote().trim()
                : "Cấp quyền thủ công bởi Admin";

        Transaction tx = Transaction.builder()
                .transactionCode(generateTransactionCode("ADM"))
                .userId(req.getUserId())
                .transactionType(TransactionType.PURCHASE)
                .amount(amount)
                .balanceBefore(BigDecimal.ZERO)
                .balanceAfter(BigDecimal.ZERO)
                .status(TransactionStatus.COMPLETED)
                .examId(req.getExamId())
                .packageId(req.getPackageId())
                .description(note)
                .paymentMethod("MANUAL_ADMIN")
                .provider("MANUAL_ADMIN")
                .paidAt(now)
                .build();
        Transaction savedTx = transactionRepository.save(tx);

        List<UserExamAccessResponse> result;
        if (hasExam) {
            result = List.of(grantExamAccess(
                    req.getUserId(),
                    req.getExamId(),
                    savedTx.getId(),
                    null,
                    adminUserId,
                    req.getDurationDays(),
                    req.getMaxAttempts()));
        } else {
            result = grantPackageAccess(
                    req.getUserId(),
                    req.getPackageId(),
                    savedTx.getId(),
                    adminUserId,
                    req.getDurationDays(),
                    req.getMaxAttempts());
        }

        log.info("Admin {} granted access txCode={} userId={} examId={} packageId={} count={}",
                adminUserId, savedTx.getTransactionCode(), req.getUserId(),
                req.getExamId(), req.getPackageId(), result.size());
        if (auditLogService != null) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("targetUserId", req.getUserId());
            if (req.getExamId() != null) detail.put("examId", req.getExamId());
            if (req.getPackageId() != null) detail.put("packageId", req.getPackageId());
            detail.put("transactionCode", savedTx.getTransactionCode());
            detail.put("grantedCount", result.size());
            auditLogService.record(
                    adminUserId,
                    AuditAction.GRANT_ACCESS,
                    hasPackage ? "EXAM_PACKAGE" : "EXAM",
                    hasPackage ? req.getPackageId() : req.getExamId(),
                    null,
                    detail,
                    note
            );
        }
        return result;
    }

    @Override
    @Transactional
    public void revokeExamAccess(Long userId, Long examId) {
        UserExamAccess access = userExamAccessRepository.findByUserIdAndExamId(userId, examId)
                .orElseThrow(() -> AppException.notFound("UserExamAccess", userId + ":" + examId));
        OffsetDateTime now = OffsetDateTime.now();
        access.setRevokedAt(now);
        userExamAccessRepository.save(access);
        log.info("Revoked exam access userId={} examId={}", userId, examId);
        if (auditLogService != null) {
            auditLogService.record(
                    AuditAction.REVOKE_ACCESS,
                    "USER_EXAM_ACCESS",
                    access.getId(),
                    Map.of("userId", userId, "examId", examId, "active", true),
                    Map.of("userId", userId, "examId", examId, "revokedAt", now.toString()),
                    "Thu hồi quyền truy cập đề thi"
            );
        }
    }

    @Override
    public List<UserExamAccessResponse> listMyAccess(Long userId) {
        OffsetDateTime now = OffsetDateTime.now();
        List<UserExamAccess> entries = userExamAccessRepository.findActiveByUserId(userId, now);
        return mapAccessList(entries, now);
    }

    @Override
    public List<UserExamAccessResponse> listUserAccess(Long userId) {
        OffsetDateTime now = OffsetDateTime.now();
        List<UserExamAccess> entries = userExamAccessRepository.findByUserIdOrderByGrantedAtDesc(userId);
        return mapAccessList(entries, now);
    }

    @Override
    public Page<TransactionResponse> listAdminTransactions(TransactionStatus status, Pageable pageable) {
        Page<Transaction> page = status != null
                ? transactionRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                : transactionRepository.findAllByOrderByCreatedAtDesc(pageable);
        return page.map(this::toTransactionResponse);
    }

    @Override
    public Page<TransactionResponse> listMyTransactions(Long userId, Pageable pageable) {
        return transactionRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::toTransactionResponse);
    }

    private UserExamAccess updateExistingAccess(
            UserExamAccess existing,
            Long transactionId,
            Long packageId,
            Long grantedBy,
            Integer durationDays,
            Integer maxAttempts,
            OffsetDateTime now) {
        boolean wasActive = isActiveAt(existing, now);
        existing.setRevokedAt(null);
        if (transactionId != null) {
            existing.setTransactionId(transactionId);
        }
        if (packageId != null) {
            existing.setPackageId(packageId);
        }
        existing.setGrantedBy(grantedBy);
        existing.setGrantedAt(now);

        if (!wasActive) {
            existing.setUsedAttempts(0);
        }

        if (durationDays != null) {
            if (wasActive && existing.getExpiresAt() == null) {
                // Keep permanent access if already active and permanent
                existing.setExpiresAt(null);
            } else {
                OffsetDateTime baseTime = (wasActive && existing.getExpiresAt() != null && existing.getExpiresAt().isAfter(now))
                        ? existing.getExpiresAt()
                        : now;
                existing.setExpiresAt(baseTime.plusDays(durationDays));
            }
        } else {
            existing.setExpiresAt(null);
        }

        if (maxAttempts == null || (wasActive && existing.getMaxAttempts() == null)) {
            existing.setMaxAttempts(null);
        } else if (wasActive) {
            existing.setMaxAttempts(existing.getMaxAttempts() + maxAttempts);
        } else {
            existing.setMaxAttempts(maxAttempts);
        }
        return existing;
    }

    private List<UserExamAccessResponse> mapAccessList(List<UserExamAccess> entries, OffsetDateTime now) {
        if (entries.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> examIds = entries.stream()
                .map(UserExamAccess::getExamId)
                .collect(Collectors.toSet());
        Map<Long, Exam> examMap = examRepository.findAllById(examIds).stream()
                .collect(Collectors.toMap(Exam::getId, Function.identity()));
        return entries.stream()
                .map(e -> toAccessResponse(e, examMap.get(e.getExamId()), now))
                .toList();
    }

    private UserExamAccessResponse toAccessResponse(UserExamAccess access, Exam exam, OffsetDateTime now) {
        return UserExamAccessResponse.builder()
                .id(access.getId())
                .userId(access.getUserId())
                .examId(access.getExamId())
                .examCode(exam != null ? exam.getExamCode() : null)
                .examTitle(exam != null ? exam.getTitle() : null)
                .packageId(access.getPackageId())
                .transactionId(access.getTransactionId())
                .grantedBy(access.getGrantedBy())
                .grantedAt(access.getGrantedAt())
                .expiresAt(access.getExpiresAt())
                .maxAttempts(access.getMaxAttempts())
                .usedAttempts(access.getUsedAttempts())
                .revokedAt(access.getRevokedAt())
                .active(isActiveAt(access, now))
                .build();
    }

    private boolean isActiveAt(UserExamAccess access, OffsetDateTime now) {
        if (access.getRevokedAt() != null) {
            return false;
        }
        if (access.getExpiresAt() != null && !access.getExpiresAt().isAfter(now)) {
            return false;
        }
        return access.getMaxAttempts() == null || access.getUsedAttempts() < access.getMaxAttempts();
    }

    private TransactionResponse toTransactionResponse(Transaction tx) {
        return TransactionResponse.builder()
                .id(tx.getId())
                .transactionCode(tx.getTransactionCode())
                .userId(tx.getUserId())
                .transactionType(tx.getTransactionType())
                .amount(tx.getAmount())
                .receivedAmount(tx.getReceivedAmount())
                .status(tx.getStatus())
                .examId(tx.getExamId())
                .packageId(tx.getPackageId())
                .description(tx.getDescription())
                .paymentMethod(tx.getPaymentMethod())
                .provider(tx.getProvider())
                .providerTxId(tx.getProviderTxId())
                .expiresAt(tx.getExpiresAt())
                .paidAt(tx.getPaidAt())
                .createdAt(tx.getCreatedAt())
                .build();
    }

    private static String generateTransactionCode(String prefix) {
        return prefix + UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 9)
                .toUpperCase(Locale.ROOT);
    }
}
