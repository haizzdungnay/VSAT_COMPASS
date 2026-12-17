package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.AdminGrantAccessRequest;
import com.vsatcompass.api.dto.response.UserExamAccessResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamPackage;
import com.vsatcompass.api.entity.PackageExam;
import com.vsatcompass.api.entity.Transaction;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.UserExamAccess;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.PackageType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamPackageRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.PackageExamRepository;
import com.vsatcompass.api.repository.TransactionRepository;
import com.vsatcompass.api.repository.UserExamAccessRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.impl.EntitlementServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("EntitlementService - MON-1 access control & granting")
class EntitlementServiceTest {

    @Mock UserExamAccessRepository userExamAccessRepository;
    @Mock TransactionRepository transactionRepository;
    @Mock ExamRepository examRepository;
    @Mock ExamPackageRepository examPackageRepository;
    @Mock PackageExamRepository packageExamRepository;
    @Mock UserRepository userRepository;

    @InjectMocks EntitlementServiceImpl entitlementService;

    @Test
    @DisplayName("hasExamAccess allows FREE exam without querying DB and checks active entitlement for PAID")
    void hasExamAccess_freeVsPaid() {
        Exam freeExam = Exam.builder().id(1L).pricingType(ExamPricingType.FREE).build();
        assertThat(entitlementService.hasExamAccess(null, freeExam)).isTrue();
        verifyNoInteractions(userExamAccessRepository);

        Exam paidExam = Exam.builder().id(2L).pricingType(ExamPricingType.PAID).build();
        assertThat(entitlementService.hasExamAccess(null, paidExam)).isFalse();

        when(userExamAccessRepository.hasActiveAccess(eq(10L), eq(2L), any())).thenReturn(true);
        assertThat(entitlementService.hasExamAccess(10L, paidExam)).isTrue();
    }

    @Test
    @DisplayName("consumeExamAccessIfPaid throws 403 when atomic attempt increment returns 0")
    void consumeExamAccessIfPaid_exhaustedOrMissingThrows403() {
        Exam paidExam = Exam.builder().id(2L).pricingType(ExamPricingType.PAID).build();
        when(userExamAccessRepository.incrementUsedAttemptsIfAllowed(eq(10L), eq(2L), any())).thenReturn(0);

        assertThatThrownBy(() -> entitlementService.consumeExamAccessIfPaid(10L, paidExam))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    @DisplayName("grantExamAccess upserts revoked access, clears revokedAt, resets usedAttempts")
    void grantExamAccess_regrantRevokedResetsUsedAttempts() {
        Exam exam = Exam.builder().id(2L).examCode("PAID_1").title("Paid 1").build();
        UserExamAccess revoked = UserExamAccess.builder()
                .id(50L)
                .userId(10L)
                .examId(2L)
                .usedAttempts(3)
                .maxAttempts(3)
                .revokedAt(OffsetDateTime.now().minusDays(1))
                .build();

        when(examRepository.findById(2L)).thenReturn(Optional.of(exam));
        when(userExamAccessRepository.findByUserIdAndExamId(10L, 2L)).thenReturn(Optional.of(revoked));
        when(userExamAccessRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UserExamAccessResponse resp = entitlementService.grantExamAccess(10L, 2L, 99L, null, 1L, 30, 5);

        assertThat(resp.isActive()).isTrue();
        assertThat(resp.getRevokedAt()).isNull();
        assertThat(resp.getUsedAttempts()).isZero();
        assertThat(resp.getMaxAttempts()).isEqualTo(5);
        assertThat(resp.getExpiresAt()).isAfter(OffsetDateTime.now().plusDays(29));
    }

    @Test
    @DisplayName("adminManualGrant validates target and creates COMPLETED transaction + package entitlements")
    void adminManualGrant_packageFlow() {
        User student = User.builder().id(10L).email("student@vsat.com").build();
        ExamPackage pkg = ExamPackage.builder()
                .id(3L)
                .code("COMBO_TOAN")
                .name("Combo Toan")
                .packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("99000.00"))
                .durationDays(90)
                .build();
        Exam ex1 = Exam.builder().id(101L).examCode("E1").title("Exam 1").build();
        Exam ex2 = Exam.builder().id(102L).examCode("E2").title("Exam 2").build();

        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(examPackageRepository.existsById(3L)).thenReturn(true);
        when(examPackageRepository.findById(3L)).thenReturn(Optional.of(pkg));
        when(packageExamRepository.findByPackageId(3L)).thenReturn(List.of(
                PackageExam.builder().id(1L).packageId(3L).examId(101L).build(),
                PackageExam.builder().id(2L).packageId(3L).examId(102L).build()
        ));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            tx.setId(777L);
            return tx;
        });
        when(examRepository.findById(101L)).thenReturn(Optional.of(ex1));
        when(examRepository.findById(102L)).thenReturn(Optional.of(ex2));
        when(userExamAccessRepository.findByUserIdAndExamId(eq(10L), any())).thenReturn(Optional.empty());
        when(userExamAccessRepository.save(any(UserExamAccess.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminGrantAccessRequest req = AdminGrantAccessRequest.builder()
                .userId(10L)
                .packageId(3L)
                .amount(new BigDecimal("99000.00"))
                .build();

        List<UserExamAccessResponse> result = entitlementService.adminManualGrant(1L, req);

        assertThat(result).hasSize(2);
        assertThat(result).allMatch(r -> r.getTransactionId().equals(777L) && r.getPackageId().equals(3L) && r.isActive());
        verify(transactionRepository).save(any(Transaction.class));
    }

    @Test
    @DisplayName("adminManualGrant rejects when both examId and packageId are null or both set")
    void adminManualGrant_invalidTargetThrows400() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(User.builder().id(10L).build()));

        assertThatThrownBy(() -> entitlementService.adminManualGrant(1L,
                AdminGrantAccessRequest.builder().userId(10L).build()))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED"));

        assertThatThrownBy(() -> entitlementService.adminManualGrant(1L,
                AdminGrantAccessRequest.builder().userId(10L).examId(1L).packageId(2L).build()))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("revokeExamAccess stamps revokedAt on existing entitlement")
    void revokeExamAccess_setsRevokedAt() {
        UserExamAccess access = UserExamAccess.builder().id(5L).userId(10L).examId(2L).build();
        when(userExamAccessRepository.findByUserIdAndExamId(10L, 2L)).thenReturn(Optional.of(access));

        entitlementService.revokeExamAccess(10L, 2L);

        assertThat(access.getRevokedAt()).isNotNull();
        verify(userExamAccessRepository).save(access);
    }

    @Test
    @DisplayName("P1-2: grantExamAccess preserves unlimited maxAttempts=null when active entitlement already unlimited")
    void grantExamAccess_preservesUnlimitedAttemptsWhenActive() {
        Exam exam = Exam.builder().id(2L).examCode("PAID_1").title("Paid 1").build();
        UserExamAccess unlimited = UserExamAccess.builder()
                .id(51L)
                .userId(10L)
                .examId(2L)
                .usedAttempts(5)
                .maxAttempts(null)
                .expiresAt(null)
                .revokedAt(null)
                .build();

        when(examRepository.findById(2L)).thenReturn(Optional.of(exam));
        when(userExamAccessRepository.findByUserIdAndExamId(10L, 2L)).thenReturn(Optional.of(unlimited));
        when(userExamAccessRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UserExamAccessResponse resp = entitlementService.grantExamAccess(10L, 2L, 100L, 7L, null, 30, 3);

        assertThat(resp.isActive()).isTrue();
        assertThat(resp.getMaxAttempts()).isNull();
        assertThat(resp.getExpiresAt()).isNull();
        assertThat(resp.getUsedAttempts()).isEqualTo(5);
    }

    @Test
    @DisplayName("P2-2: grantPackageAccess sorts mappings by examId ASC before acquiring pg_advisory_xact_lock")
    void grantPackageAccess_acquiresAdvisoryLocksInAscendingExamIdOrder() {
        ExamPackage pkg = ExamPackage.builder()
                .id(4L).code("COMBO_LOCK").name("Combo").packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("99000")).durationDays(30).build();
        when(examPackageRepository.findById(4L)).thenReturn(Optional.of(pkg));
        when(packageExamRepository.findByPackageId(4L)).thenReturn(List.of(
                PackageExam.builder().id(1L).packageId(4L).examId(300L).build(),
                PackageExam.builder().id(2L).packageId(4L).examId(100L).build(),
                PackageExam.builder().id(3L).packageId(4L).examId(200L).build()
        ));
        when(examRepository.findById(100L)).thenReturn(Optional.of(Exam.builder().id(100L).examCode("E100").title("100").build()));
        when(examRepository.findById(200L)).thenReturn(Optional.of(Exam.builder().id(200L).examCode("E200").title("200").build()));
        when(examRepository.findById(300L)).thenReturn(Optional.of(Exam.builder().id(300L).examCode("E300").title("300").build()));
        when(userExamAccessRepository.findByUserIdAndExamId(eq(10L), any())).thenReturn(Optional.empty());
        when(userExamAccessRepository.save(any(UserExamAccess.class))).thenAnswer(inv -> inv.getArgument(0));

        entitlementService.grantPackageAccess(10L, 4L, 500L, 1L, null, null);

        var inOrder = org.mockito.Mockito.inOrder(userExamAccessRepository);
        inOrder.verify(userExamAccessRepository).acquireUserExamGrantLock(10L, 100L);
        inOrder.verify(userExamAccessRepository).acquireUserExamGrantLock(10L, 200L);
        inOrder.verify(userExamAccessRepository).acquireUserExamGrantLock(10L, 300L);
    }
}
