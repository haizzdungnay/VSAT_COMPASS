package com.vsatcompass.api.service;

import com.vsatcompass.api.config.AuthProperties;
import com.vsatcompass.api.config.PaymentProperties;
import com.vsatcompass.api.dto.request.CassoWebhookPayload;
import com.vsatcompass.api.dto.request.CreatePaymentOrderRequest;
import com.vsatcompass.api.dto.request.SepayWebhookPayload;
import com.vsatcompass.api.dto.response.PaymentOrderResponse;
import com.vsatcompass.api.dto.response.TransactionResponse;
import com.vsatcompass.api.dto.response.WebhookProcessResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamPackage;
import com.vsatcompass.api.entity.PackageExam;
import com.vsatcompass.api.entity.Transaction;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.PackageType;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.entity.enums.TransactionType;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamPackageRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.PackageExamRepository;
import com.vsatcompass.api.repository.TransactionRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.impl.PaymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentService - MON-2 VietQR orders & SePay/Casso webhooks")
class PaymentServiceTest {

    @Mock TransactionRepository transactionRepository;
    @Mock ExamRepository examRepository;
    @Mock ExamPackageRepository examPackageRepository;
    @Mock PackageExamRepository packageExamRepository;
    @Mock UserRepository userRepository;
    @Mock EntitlementService entitlementService;

    private PaymentProperties paymentProperties;
    private PaymentServiceImpl paymentService;

    @BeforeEach
    void setUp() {
        paymentProperties = new PaymentProperties();
        paymentProperties.setProvider("SEPAY");
        paymentProperties.setOrderTtlMinutes(15);
        paymentProperties.getVietqr().setBankCode("MB");
        paymentProperties.getVietqr().setAccountNumber("0901234567");
        paymentProperties.getVietqr().setAccountName("NGUYEN VAN A");
        paymentProperties.getSepay().setApiKey("sepay-secret-key");
        paymentProperties.getCasso().setSecureToken("casso-secret-token");

        paymentService = new PaymentServiceImpl(
                transactionRepository,
                examRepository,
                examPackageRepository,
                packageExamRepository,
                userRepository,
                entitlementService,
                paymentProperties
        );
    }

    @Test
    @DisplayName("createOrder rejects 503 when VietQR bank config is missing")
    void createOrder_unconfigured_throws503() {
        paymentProperties.getVietqr().setBankCode("");
        when(userRepository.findById(10L)).thenReturn(Optional.of(User.builder().id(10L).build()));

        assertThatThrownBy(() -> paymentService.createOrder(10L,
                CreatePaymentOrderRequest.builder().examId(1L).build()))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    @DisplayName("createOrder creates PAID exam order with QR URL and reuses active pending order")
    void createOrder_paidExam_createsAndReusesPending() {
        Exam paidExam = Exam.builder()
                .id(5L)
                .examCode("MATH_VIP_01")
                .title("De Toan VIP")
                .status(ExamStatus.PUBLISHED)
                .pricingType(ExamPricingType.PAID)
                .price(new BigDecimal("50000.00"))
                .build();

        when(userRepository.findById(10L)).thenReturn(Optional.of(User.builder().id(10L).build()));
        when(examRepository.findByIdAndStatus(5L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(paidExam));
        when(entitlementService.hasExamAccess(10L, paidExam)).thenReturn(false);
        when(transactionRepository.findFirstByUserIdAndExamIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                eq(10L), eq(5L), eq(TransactionStatus.PENDING), any()))
                .thenReturn(Optional.empty());
        when(transactionRepository.findByTransactionCode(any())).thenReturn(Optional.empty());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            tx.setId(99L);
            return tx;
        });

        PaymentOrderResponse created = paymentService.createOrder(10L,
                CreatePaymentOrderRequest.builder().examId(5L).build());

        assertThat(created.getTransactionId()).isEqualTo(99L);
        assertThat(created.getOrderCode()).matches("^VSAT[A-Z0-9]{8}$");
        assertThat(created.getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(created.getQrImageUrl()).contains("MB-0901234567-compact2.png?amount=50000&addInfo=" + created.getOrderCode());
        assertThat(created.getQrImageUrl()).contains("accountName=NGUYEN%20VAN%20A");

        Transaction existingTx = Transaction.builder()
                .id(99L)
                .transactionCode(created.getOrderCode())
                .userId(10L)
                .examId(5L)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .paymentMethod("VIETQR")
                .provider("SEPAY")
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .build();
        when(transactionRepository.findFirstByUserIdAndExamIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                eq(10L), eq(5L), eq(TransactionStatus.PENDING), any()))
                .thenReturn(Optional.of(existingTx));

        PaymentOrderResponse reused = paymentService.createOrder(10L,
                CreatePaymentOrderRequest.builder().examId(5L).build());
        assertThat(reused.getOrderCode()).isEqualTo(created.getOrderCode());
        verify(transactionRepository).save(any(Transaction.class));
    }

    @Test
    @DisplayName("createOrder throws 409 when student already owns PAID exam")
    void createOrder_alreadyOwned_throws409() {
        Exam paidExam = Exam.builder()
                .id(5L)
                .status(ExamStatus.PUBLISHED)
                .pricingType(ExamPricingType.PAID)
                .price(new BigDecimal("50000.00"))
                .build();
        when(userRepository.findById(10L)).thenReturn(Optional.of(User.builder().id(10L).build()));
        when(examRepository.findByIdAndStatus(5L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(paidExam));
        when(entitlementService.hasExamAccess(10L, paidExam)).thenReturn(true);

        assertThatThrownBy(() -> paymentService.createOrder(10L,
                CreatePaymentOrderRequest.builder().examId(5L).build()))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("getOrderStatus enforces ownership and lazily expires overdue PENDING order")
    void getOrderStatus_idorAndLazyExpiry() {
        Transaction expiredPending = Transaction.builder()
                .id(12L)
                .transactionCode("VSATABCD1234")
                .userId(10L)
                .packageId(3L)
                .amount(new BigDecimal("99000.00"))
                .status(TransactionStatus.PENDING)
                .expiresAt(OffsetDateTime.now().minusMinutes(2))
                .build();

        when(transactionRepository.findByTransactionCode("VSATABCD1234"))
                .thenReturn(Optional.of(expiredPending));
        when(transactionRepository.expireOverduePendingTransactionById(
                eq(12L), eq(TransactionStatus.PENDING), eq(TransactionStatus.EXPIRED), any()))
                .thenReturn(1);
        when(examPackageRepository.findById(3L)).thenReturn(Optional.of(
                ExamPackage.builder().id(3L).name("Combo VIP").packageType(PackageType.COMBO_PACK).build()));

        assertThatThrownBy(() -> paymentService.getOrderStatus(99L, "VSATABCD1234"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        PaymentOrderResponse polled = paymentService.getOrderStatus(10L, "vsatabcd1234");
        assertThat(polled.getStatus()).isEqualTo(TransactionStatus.EXPIRED);
        assertThat(polled.getQrImageUrl()).isNull();
        verify(transactionRepository, never()).save(any(Transaction.class));
    }

    @Test
    @DisplayName("handleSepayWebhook fails closed on invalid or missing Apikey")
    void sepayWebhook_invalidAuth_throws401() {
        SepayWebhookPayload payload = SepayWebhookPayload.builder()
                .id(101L)
                .transferType("in")
                .transferAmount(new BigDecimal("50000"))
                .content("Thanh toan VSATABCD1234")
                .build();

        assertThatThrownBy(() -> paymentService.handleSepayWebhook("Apikey wrong", payload, "{}"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        paymentProperties.getSepay().setApiKey("");
        assertThatThrownBy(() -> paymentService.handleSepayWebhook("Apikey sepay-secret-key", payload, "{}"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    @DisplayName("handleSepayWebhook completes PENDING order, grants exam access, and ignores duplicate replay")
    void sepayWebhook_happyPathAndIdempotentReplay() {
        Transaction tx = Transaction.builder()
                .id(55L)
                .transactionCode("VSATABCD1234")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .examId(5L)
                .build();

        SepayWebhookPayload payload = SepayWebhookPayload.builder()
                .id(9001L)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("50000"))
                .content("MBVCB.12345.VSATABCD1234.CT")
                .referenceCode("FT26001")
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9001")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATABCD1234")).thenReturn(Optional.of(tx));
        when(userRepository.findById(10L)).thenReturn(Optional.of(
                User.builder().id(10L).status(UserStatus.ACTIVE).build()));
        when(examRepository.findByIdAndStatus(5L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(
                Exam.builder().id(5L).status(ExamStatus.PUBLISHED).pricingType(ExamPricingType.PAID)
                        .price(new BigDecimal("50000.00")).build()));
        when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse first = paymentService.handleSepayWebhook(
                "Apikey sepay-secret-key", payload, "{\"id\":9001}");

        assertThat(first.isSuccess()).isTrue();
        assertThat(first.isProcessed()).isTrue();
        assertThat(first.getStatus()).isEqualTo("COMPLETED");
        assertThat(first.getOrderCode()).isEqualTo("VSATABCD1234");
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(tx.getPaidAt()).isNotNull();
        verify(entitlementService).grantExamAccess(10L, 5L, 55L, null, null, null, null);

        // Replay must be idempotent with no duplicate entitlement grant
        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9001")).thenReturn(true);
        WebhookProcessResponse replay = paymentService.handleSepayWebhook(
                "Apikey sepay-secret-key", payload, "{\"id\":9001}");

        assertThat(replay.isSuccess()).isTrue();
        assertThat(replay.isProcessed()).isFalse();
        assertThat(replay.getReason()).isEqualTo("already_processed");
    }

    @Test
    @DisplayName("handleSepayWebhook marks underpayment as MANUAL_REVIEW without granting access")
    void sepayWebhook_underpayment_marksManualReview() {
        Transaction tx = Transaction.builder()
                .id(56L)
                .transactionCode("VSATUNDR1234")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .examId(5L)
                .description("Thanh toan")
                .build();

        SepayWebhookPayload payload = SepayWebhookPayload.builder()
                .id(9002L)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("10000"))
                .content("VSATUNDR1234")
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9002")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATUNDR1234")).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse resp = paymentService.handleSepayWebhook(
                "Apikey sepay-secret-key", payload, "{}");

        assertThat(resp.isProcessed()).isFalse();
        assertThat(resp.getStatus()).isEqualTo("MANUAL_REVIEW");
        assertThat(resp.getReason()).isEqualTo("underpayment");
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.MANUAL_REVIEW);
        verifyNoInteractions(entitlementService);
    }

    @Test
    @DisplayName("handleCassoWebhook verifies secure-token and unlocks active PENDING package order")
    void cassoWebhook_unlocksPackageOrder() {
        Transaction tx = Transaction.builder()
                .id(60L)
                .transactionCode("VSATPACK9988")
                .userId(22L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("99000.00"))
                .status(TransactionStatus.PENDING)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .packageId(7L)
                .build();

        CassoWebhookPayload payload = CassoWebhookPayload.builder()
                .error(0)
                .data(List.of(
                        CassoWebhookPayload.CassoTransactionItem.builder()
                                .id(7001L)
                                .tid("TID-7001")
                                .description("Chuyen tien VSATPACK9988")
                                .amount(new BigDecimal("99000"))
                                .bankSubAccId("0901234567")
                                .build()))
                .build();

        assertThatThrownBy(() -> paymentService.handleCassoWebhook("bad-token", payload, "{}"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        when(transactionRepository.existsByProviderAndProviderTxId("CASSO", "7001")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATPACK9988")).thenReturn(Optional.of(tx));
        when(userRepository.findById(22L)).thenReturn(Optional.of(
                User.builder().id(22L).status(UserStatus.ACTIVE).build()));
        when(examPackageRepository.findByIdAndIsActiveTrue(7L)).thenReturn(Optional.of(
                ExamPackage.builder().id(7L).isActive(true).build()));
        when(packageExamRepository.findByPackageId(7L)).thenReturn(List.of(
                PackageExam.builder().packageId(7L).examId(101L).build()));
        when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse resp = paymentService.handleCassoWebhook("casso-secret-token", payload, "{}");

        assertThat(resp.isProcessed()).isTrue();
        assertThat(resp.getProcessedCount()).isEqualTo(1);
        assertThat(resp.getOrderCode()).isEqualTo("VSATPACK9988");
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        verify(entitlementService).grantPackageAccess(22L, 7L, 60L, null, null, null);
    }

    @Test
    @DisplayName("adminApproveTransaction approves MANUAL_REVIEW order and grants entitlement")
    void adminApproveTransaction_grantsAccess() {
        Transaction tx = Transaction.builder()
                .id(70L)
                .transactionCode("VSATMANU1122")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.MANUAL_REVIEW)
                .examId(5L)
                .build();

        when(transactionRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        TransactionResponse resp = paymentService.adminApproveTransaction(1L, 70L, "Da nhan bu 40k");

        assertThat(resp.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(resp.getPaidAt()).isNotNull();
        verify(entitlementService).grantExamAccess(10L, 5L, 70L, null, 1L, null, null);
    }

    @Test
    @DisplayName("cancelOrder cancels PENDING order and rejects non-PENDING order")
    void cancelOrder_stateTransition() {
        Transaction pending = Transaction.builder()
                .id(80L)
                .transactionCode("VSATCANC1111")
                .userId(10L)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .build();
        when(transactionRepository.findByTransactionCodeForUpdate("VSATCANC1111")).thenReturn(Optional.of(pending));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentOrderResponse cancelled = paymentService.cancelOrder(10L, "VSATCANC1111");
        assertThat(cancelled.getStatus()).isEqualTo(TransactionStatus.FAILED);

        assertThatThrownBy(() -> paymentService.cancelOrder(10L, "VSATCANC1111"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verify(entitlementService, never()).grantExamAccess(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("P0-1: handleCassoWebhook isolates failing batch items so valid items still commit")
    void cassoWebhook_batchIsolatesPoisonPill() {
        Transaction validTx = Transaction.builder()
                .id(61L)
                .transactionCode("VSATGOOD2233")
                .userId(22L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .examId(5L)
                .build();

        CassoWebhookPayload payload = CassoWebhookPayload.builder()
                .error(0)
                .data(List.of(
                        CassoWebhookPayload.CassoTransactionItem.builder()
                                .id(7101L)
                                .tid("TID-POISON")
                                .description("VSATBAD99999")
                                .amount(new BigDecimal("50000"))
                                .bankSubAccId("0901234567")
                                .build(),
                        CassoWebhookPayload.CassoTransactionItem.builder()
                                .id(7102L)
                                .tid("TID-GOOD")
                                .description("VSATGOOD2233")
                                .amount(new BigDecimal("50000"))
                                .bankSubAccId("0901234567")
                                .build()))
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("CASSO", "7101")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATBAD99999"))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint \"uq_transactions_provider_tx_id\""));
        when(transactionRepository.existsByProviderAndProviderTxId("CASSO", "7102")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATGOOD2233")).thenReturn(Optional.of(validTx));
        when(userRepository.findById(22L)).thenReturn(Optional.of(
                User.builder().id(22L).status(UserStatus.ACTIVE).build()));
        when(examRepository.findByIdAndStatus(5L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(
                Exam.builder().id(5L).status(ExamStatus.PUBLISHED).pricingType(ExamPricingType.PAID)
                        .price(new BigDecimal("50000.00")).build()));
        when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse resp = paymentService.handleCassoWebhook("casso-secret-token", payload, "{\"full\":\"batch\"}");

        assertThat(resp.isProcessed()).isTrue();
        assertThat(resp.getProcessedCount()).isEqualTo(1);
        assertThat(resp.getOrderCode()).isEqualTo("VSATGOOD2233");
        // Individual matched Casso item JSON is stored, not the entire batch
        assertThat(validTx.getRawPayload()).contains("TID-GOOD").doesNotContain("TID-POISON");
        assertThat(validTx.getReceivedAmount()).isEqualTo(50000L);
        verify(entitlementService).grantExamAccess(22L, 5L, 61L, null, null, null, null);
    }

    @Test
    @DisplayName("P0-6: Casso webhook rethrows non-idempotency DataIntegrityViolationException and unexpected RuntimeException")
    void cassoWebhook_rethrowsNonDuplicateErrors() {
        CassoWebhookPayload payload = CassoWebhookPayload.builder()
                .error(0)
                .data(List.of(
                        CassoWebhookPayload.CassoTransactionItem.builder()
                                .id(7201L)
                                .tid("TID-ERR")
                                .description("VSATERR12345")
                                .amount(new BigDecimal("50000"))
                                .bankSubAccId("0901234567")
                                .build()))
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("CASSO", "7201")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATERR12345"))
                .thenThrow(new DataIntegrityViolationException("violates foreign key constraint fk_tx_user"));

        assertThatThrownBy(() -> paymentService.handleCassoWebhook("casso-secret-token", payload, "{}"))
                .isInstanceOf(DataIntegrityViolationException.class);

        org.mockito.Mockito.doThrow(new IllegalStateException("Transient DB outage"))
                .when(transactionRepository).findByTransactionCodeForUpdate("VSATERR12345");

        assertThatThrownBy(() -> paymentService.handleCassoWebhook("casso-secret-token", payload, "{}"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("P0-6: MANUAL_REVIEW appends subsequent transfer evidence and accumulates receivedAmount without overwriting")
    void sepayWebhook_manualReviewAppendsEvidence() {
        Transaction tx = Transaction.builder()
                .id(63L)
                .transactionCode("VSATPART1234")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .receivedAmount(20000L)
                .status(TransactionStatus.MANUAL_REVIEW)
                .externalRef("REF-1")
                .rawPayload("{\"first\":1}")
                .description("Thanh toán đề [UNDERPAID: received=20000, expected=50000.00]")
                .examId(5L)
                .build();

        SepayWebhookPayload payload = SepayWebhookPayload.builder()
                .id(9022L)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("50000"))
                .referenceCode("REF-2")
                .content("VSATPART1234")
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9022")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATPART1234")).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        paymentService.handleSepayWebhook("Apikey sepay-secret-key", payload, "{\"second\":2}");

        assertThat(tx.getReceivedAmount()).isEqualTo(70000L);
        assertThat(tx.getExternalRef()).contains("REF-1").contains("REF-2");
        assertThat(tx.getRawPayload()).contains("\"first\":1").contains("\"second\":2");
        assertThat(tx.getDescription()).contains("[UNDERPAID:").contains("[PAID_ON_MANUAL_REVIEW]");
    }

    @Test
    @DisplayName("P0-2: getOrderStatus preserves concurrent COMPLETED commit when atomic expire updates 0 rows")
    void getOrderStatus_preservesConcurrentCompleted() {
        Transaction staleRead = Transaction.builder()
                .id(13L)
                .transactionCode("VSATRACE2233")
                .userId(10L)
                .examId(5L)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .expiresAt(OffsetDateTime.now().minusSeconds(5))
                .build();
        Transaction committedCompleted = Transaction.builder()
                .id(13L)
                .transactionCode("VSATRACE2233")
                .userId(10L)
                .examId(5L)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.COMPLETED)
                .paidAt(OffsetDateTime.now())
                .build();

        when(transactionRepository.findByTransactionCode("VSATRACE2233"))
                .thenReturn(Optional.of(staleRead))
                .thenReturn(Optional.of(committedCompleted));
        when(transactionRepository.expireOverduePendingTransactionById(
                eq(13L), eq(TransactionStatus.PENDING), eq(TransactionStatus.EXPIRED), any()))
                .thenReturn(0);
        when(examRepository.findById(5L)).thenReturn(Optional.of(Exam.builder().id(5L).title("Math").build()));

        PaymentOrderResponse polled = paymentService.getOrderStatus(10L, "VSATRACE2233");

        assertThat(polled.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(polled.getPaidAt()).isNotNull();
        verify(transactionRepository, never()).save(any(Transaction.class));
    }

    @Test
    @DisplayName("P0-3: expired and overdue PENDING orders go to MANUAL_REVIEW instead of auto-unlocking")
    void sepayWebhook_expiredOrderMarkedManualReview() {
        Transaction expiredTx = Transaction.builder()
                .id(62L)
                .transactionCode("VSATEXPR1234")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.EXPIRED)
                .examId(5L)
                .build();

        SepayWebhookPayload payload = SepayWebhookPayload.builder()
                .id(9010L)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("50000"))
                .content("VSATEXPR1234")
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9010")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATEXPR1234")).thenReturn(Optional.of(expiredTx));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse resp = paymentService.handleSepayWebhook("Apikey sepay-secret-key", payload, "{}");

        assertThat(resp.isProcessed()).isFalse();
        assertThat(resp.getStatus()).isEqualTo("MANUAL_REVIEW");
        assertThat(resp.getReason()).isEqualTo("paid_after_expired");
        assertThat(expiredTx.getStatus()).isEqualTo(TransactionStatus.MANUAL_REVIEW);
        assertThat(expiredTx.getDescription()).contains("[PAID_AFTER_EXPIRED]");
        verifyNoInteractions(entitlementService);
    }

    @Test
    @DisplayName("P0-4: missing or non-numeric incoming accountNumber is rejected fail-closed")
    void sepayWebhook_missingAccountNumberRejected() {
        SepayWebhookPayload payload = SepayWebhookPayload.builder()
                .id(9011L)
                .transferType("in")
                .accountNumber("")
                .transferAmount(new BigDecimal("50000"))
                .content("VSATABCD2233")
                .build();

        WebhookProcessResponse resp = paymentService.handleSepayWebhook("Apikey sepay-secret-key", payload, "{}");

        assertThat(resp.isProcessed()).isFalse();
        assertThat(resp.getReason()).isEqualTo("account_mismatch");
        verify(transactionRepository, never()).findByTransactionCodeForUpdate(any());
        verifyNoInteractions(entitlementService);
    }

    @Test
    @DisplayName("P1-1: raw webhook verifies auth before JSON parsing (malformed JSON + bad auth returns 401)")
    void webhookRaw_authCheckedBeforeJsonParse() {
        assertThatThrownBy(() -> paymentService.handleSepayWebhookRaw("Apikey wrong", "{bad"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> paymentService.handleCassoWebhookRaw("wrong-token", "{bad"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> paymentService.handleSepayWebhookRaw("Apikey sepay-secret-key", "{bad"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("P1-3 & P2-3: concatenated bank memo matches fallback regex and existing provider is preserved")
    void sepayWebhook_concatenatedMemoAndProviderPreserved() {
        Transaction existingManual = Transaction.builder()
                .id(63L)
                .transactionCode("VSATABCD2345")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .provider("SEPAY")
                .providerTxId("SEPAY-FIRST")
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .examId(5L)
                .build();

        CassoWebhookPayload payload = CassoWebhookPayload.builder()
                .error(0)
                .data(List.of(CassoWebhookPayload.CassoTransactionItem.builder()
                        .id(8801L)
                        .tid("TID-8801")
                        .description("CTVSATABCD2345FT")
                        .amount(new BigDecimal("50000"))
                        .bankSubAccId("0901234567")
                        .build()))
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("CASSO", "8801")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATABCD2345")).thenReturn(Optional.of(existingManual));
        when(userRepository.findById(10L)).thenReturn(Optional.of(
                User.builder().id(10L).status(UserStatus.ACTIVE).build()));
        when(examRepository.findByIdAndStatus(5L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(
                Exam.builder().id(5L).status(ExamStatus.PUBLISHED).pricingType(ExamPricingType.PAID)
                        .price(new BigDecimal("50000.00")).build()));
        when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse resp = paymentService.handleCassoWebhook("casso-secret-token", payload, "{}");

        assertThat(resp.isProcessed()).isTrue();
        assertThat(existingManual.getProvider()).isEqualTo("SEPAY");
        assertThat(existingManual.getProviderTxId()).isEqualTo("SEPAY-FIRST");
    }

    @Test
    @DisplayName("P2-2: createOrder expires stale PENDING order when price changed")
    void createOrder_priceChangeExpiresOldPending() {
        Exam repricedExam = Exam.builder()
                .id(5L)
                .examCode("MATH_VIP_01")
                .title("De Toan VIP")
                .status(ExamStatus.PUBLISHED)
                .pricingType(ExamPricingType.PAID)
                .price(new BigDecimal("80000"))
                .build();
        Transaction oldPending = Transaction.builder()
                .id(77L)
                .transactionCode("VSATOLD12345")
                .userId(10L)
                .examId(5L)
                .amount(new BigDecimal("50000"))
                .status(TransactionStatus.PENDING)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .build();

        when(userRepository.findById(10L)).thenReturn(Optional.of(User.builder().id(10L).build()));
        when(examRepository.findByIdAndStatus(5L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(repricedExam));
        when(entitlementService.hasExamAccess(10L, repricedExam)).thenReturn(false);
        when(transactionRepository.findFirstByUserIdAndExamIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                eq(10L), eq(5L), eq(TransactionStatus.PENDING), any()))
                .thenReturn(Optional.of(oldPending));
        when(transactionRepository.findByTransactionCode(any())).thenReturn(Optional.empty());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction saved = inv.getArgument(0);
            saved.setId(78L);
            return saved;
        });

        PaymentOrderResponse fresh = paymentService.createOrder(10L,
                CreatePaymentOrderRequest.builder().examId(5L).build());

        verify(transactionRepository).expirePendingTransactionById(
                eq(77L), eq(TransactionStatus.PENDING), eq(TransactionStatus.EXPIRED), any());
        assertThat(fresh.getOrderCode()).isNotEqualTo("VSATOLD12345");
        assertThat(fresh.getAmount()).isEqualByComparingTo("80000");
        lenient().when(packageExamRepository.findByPackageId(any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("AUTH-1: createOrder blocks unverified user with 403 EMAIL_NOT_VERIFIED when requireEmailVerifiedForPurchase=true")
    void createOrder_unverifiedUserBlockedWhenRequired() {
        AuthProperties authProps = new AuthProperties();
        authProps.setRequireEmailVerifiedForPurchase(true);
        ReflectionTestUtils.setField(paymentService, "authProperties", authProps);

        when(userRepository.findById(10L)).thenReturn(Optional.of(
                User.builder().id(10L).emailVerified(false).build()));

        assertThatThrownBy(() -> paymentService.createOrder(10L,
                CreatePaymentOrderRequest.builder().examId(5L).build()))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("EMAIL_NOT_VERIFIED");
                });
    }

    @Test
    @DisplayName("P2-4: webhook marks MANUAL_REVIEW without granting access when order owner is DEACTIVATED")
    void sepayWebhook_deactivatedOwnerMarkedManualReview() {
        Transaction tx = Transaction.builder()
                .id(64L)
                .transactionCode("VSATDELU1234")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .status(TransactionStatus.PENDING)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .examId(5L)
                .build();
        SepayWebhookPayload payload = SepayWebhookPayload.builder()
                .id(9020L)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("50000"))
                .content("VSATDELU1234")
                .build();

        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9020")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATDELU1234")).thenReturn(Optional.of(tx));
        when(userRepository.findById(10L)).thenReturn(Optional.of(
                User.builder().id(10L).status(UserStatus.DEACTIVATED).build()));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse resp = paymentService.handleSepayWebhook("Apikey sepay-secret-key", payload, "{}");

        assertThat(resp.isProcessed()).isFalse();
        assertThat(resp.getStatus()).isEqualTo("MANUAL_REVIEW");
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.MANUAL_REVIEW);
        verifyNoInteractions(entitlementService);
    }

    @Test
    @DisplayName("P1-2: retried 2nd partial transfer on MANUAL_REVIEW order is deduplicated via payment_webhook_events without double-counting receivedAmount")
    void sepayWebhook_retriedSecondPartialTransfer_doesNotDoubleCount() {
        var webhookEventRepo = org.mockito.Mockito.mock(
                com.vsatcompass.api.repository.PaymentWebhookEventRepository.class);
        ReflectionTestUtils.setField(paymentService, "paymentWebhookEventRepository", webhookEventRepo);

        Transaction tx = Transaction.builder()
                .id(65L)
                .transactionCode("VSATSPLT1234")
                .userId(10L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("50000.00"))
                .receivedAmount(20000L)
                .status(TransactionStatus.MANUAL_REVIEW)
                .provider("SEPAY")
                .providerTxId("TX-PART-1")
                .externalRef("REF-1")
                .description("Thanh toán đề [UNDERPAID: received=20000, expected=50000.00]")
                .examId(5L)
                .build();

        SepayWebhookPayload secondPart = SepayWebhookPayload.builder()
                .id(9052L)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("30000"))
                .referenceCode("REF-2")
                .content("VSATSPLT1234")
                .build();

        // First delivery of 2nd partial transfer: persists event and adds 30,000 -> 50,000 total
        when(webhookEventRepo.existsByProviderAndProviderTxId("SEPAY", "9052"))
                .thenReturn(false)
                .thenReturn(true);
        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9052")).thenReturn(false);
        when(transactionRepository.findByTransactionCodeForUpdate("VSATSPLT1234")).thenReturn(Optional.of(tx));
        when(webhookEventRepo.saveAndFlush(any(com.vsatcompass.api.entity.PaymentWebhookEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookProcessResponse firstDelivery = paymentService.handleSepayWebhook(
                "Apikey sepay-secret-key", secondPart, "{\"id\":9052}");
        assertThat(firstDelivery.getStatus()).isEqualTo("MANUAL_REVIEW");
        assertThat(tx.getReceivedAmount()).isEqualTo(50000L);
        assertThat(tx.getProviderTxId()).isEqualTo("TX-PART-1");
        verify(webhookEventRepo).saveAndFlush(any(com.vsatcompass.api.entity.PaymentWebhookEvent.class));

        // Retry of the EXACT same 2nd partial transfer must be idempotently ignored (no double-count to 80,000!)
        WebhookProcessResponse retryDelivery = paymentService.handleSepayWebhook(
                "Apikey sepay-secret-key", secondPart, "{\"id\":9052}");
        assertThat(retryDelivery.isSuccess()).isTrue();
        assertThat(retryDelivery.isProcessed()).isFalse();
        assertThat(retryDelivery.getReason()).isEqualTo("already_processed");
        assertThat(tx.getReceivedAmount()).isEqualTo(50000L);

        // Concurrent race hitting uq_payment_webhook_events_provider_tx also returns already_processed cleanly
        SepayWebhookPayload racePart = SepayWebhookPayload.builder()
                .id(9053L)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("10000"))
                .content("VSATSPLT1234")
                .build();
        when(webhookEventRepo.existsByProviderAndProviderTxId("SEPAY", "9053")).thenReturn(false);
        when(transactionRepository.existsByProviderAndProviderTxId("SEPAY", "9053")).thenReturn(false);
        when(webhookEventRepo.saveAndFlush(any(com.vsatcompass.api.entity.PaymentWebhookEvent.class)))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint \"uq_payment_webhook_events_provider_tx\""));

        WebhookProcessResponse raceResp = paymentService.handleSepayWebhook(
                "Apikey sepay-secret-key", racePart, "{\"id\":9053}");
        assertThat(raceResp.isSuccess()).isTrue();
        assertThat(raceResp.isProcessed()).isFalse();
        assertThat(raceResp.getReason()).isEqualTo("already_processed");
        assertThat(tx.getReceivedAmount()).isEqualTo(50000L);
    }
}
