package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.AdminGrantAccessRequest;
import com.vsatcompass.api.dto.response.TransactionResponse;
import com.vsatcompass.api.dto.response.UserExamAccessResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Set;

public interface EntitlementService {

    boolean hasExamAccess(Long userId, Exam exam);

    Set<Long> getAccessibleExamIds(Long userId);

    boolean isVipUser(Long userId);

    default Integer getActiveAiDailyQuota(Long userId) {
        return null;
    }

    void consumeExamAccessIfPaid(Long userId, Exam exam);

    UserExamAccessResponse grantExamAccess(
            Long userId,
            Long examId,
            Long transactionId,
            Long packageId,
            Long grantedBy,
            Integer durationDays,
            Integer maxAttempts);

    List<UserExamAccessResponse> grantPackageAccess(
            Long userId,
            Long packageId,
            Long transactionId,
            Long grantedBy,
            Integer overrideDurationDays,
            Integer overrideMaxAttempts);

    List<UserExamAccessResponse> adminManualGrant(Long adminUserId, AdminGrantAccessRequest request);

    void revokeExamAccess(Long userId, Long examId);

    List<UserExamAccessResponse> listMyAccess(Long userId);

    List<UserExamAccessResponse> listUserAccess(Long userId);

    Page<TransactionResponse> listAdminTransactions(TransactionStatus status, Pageable pageable);

    Page<TransactionResponse> listMyTransactions(Long userId, Pageable pageable);
}
