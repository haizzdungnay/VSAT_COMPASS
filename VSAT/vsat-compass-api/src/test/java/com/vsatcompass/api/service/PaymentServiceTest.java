package com.vsatcompass.api.service;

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
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examPackageRepository.findById(3L)).thenReturn(Optional.of(
                ExamPackage.builder().id(3L).name("Combo VIP").packageType(PackageType.COMBO_PACK).build()));

        assertThatThrownBy(() -> paymentService.getOrderStatus(99L, "VSATABCD1234"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        PaymentOrderResponse polled = paymentService.getOrderStatus(10L, "vsatabcd1234");
        assertThat(polled.getStatus()).isEqualTo(TransactionStatus.EXPIRED);
        assertThat(polled.getQrImageUrl()).isNull();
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
    @DisplayName("handleCassoWebhook verifies secure-token and unlocks package order")
    void cassoWebhook_unlocksPackageOrder() {
        Transaction tx = Transaction.builder()
                .id(60L)
                .transactionCode("VSATPACK9988")
                .userId(22L)
                .transactionType(TransactionType.PURCHASE)
                .amount(new BigDecimal("99000.00"))
                .status(TransactionStatus.EXPIRED) // late exact payment after QR TTL still unlocks cleanly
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
}
