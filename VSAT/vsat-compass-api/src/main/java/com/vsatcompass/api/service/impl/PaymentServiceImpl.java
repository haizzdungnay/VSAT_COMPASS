package com.vsatcompass.api.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.vsatcompass.api.entity.PaymentWebhookEvent;
import com.vsatcompass.api.entity.Transaction;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.entity.enums.TransactionType;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamPackageRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.PackageExamRepository;
import com.vsatcompass.api.repository.PaymentWebhookEventRepository;
import com.vsatcompass.api.repository.TransactionRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.AuditLogService;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final String ORDER_PREFIX = "VSAT";
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int RANDOM_SUFFIX_LENGTH = 8;
    private static final Pattern ORDER_CODE_PATTERN =
            Pattern.compile("(?<![A-Z0-9])(VSAT[A-Z0-9]{8})(?![A-Z0-9])");
    private static final Pattern FALLBACK_ORDER_CODE_PATTERN =
            Pattern.compile("(VSAT[A-HJ-NP-Z2-9]{8})");
    private static final ObjectMapper DEFAULT_OBJECT_MAPPER =
            new ObjectMapper().findAndRegisterModules();
    private static final int MAX_DESCRIPTION_LEN = 500;
    private static final int MAX_RAW_PAYLOAD_LEN = 4000;

    private final SecureRandom secureRandom = new SecureRandom();

    private final TransactionRepository transactionRepository;
    private final ExamRepository examRepository;
    private final ExamPackageRepository examPackageRepository;
    private final PackageExamRepository packageExamRepository;
    private final UserRepository userRepository;
    private final EntitlementService entitlementService;
    private final PaymentProperties paymentProperties;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    @Autowired(required = false)
    private ObjectMapper objectMapper;

    @Autowired(required = false)
    private AuthProperties authProperties;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Autowired(required = false)
    private PaymentWebhookEventRepository paymentWebhookEventRepository;

    @Override
    @Transactional
    public PaymentOrderResponse createOrder(Long userId, CreatePaymentOrderRequest req) {
        if (userId == null) {
            throw AppException.notFound("User", null);
        }
        var user = userRepository.findById(userId)
                .orElseThrow(() -> AppException.notFound("User", userId));
        if (authProperties != null
                && authProperties.isRequireEmailVerifiedForPurchase()
                && !Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new AppException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
                    "Vui lòng xác thực email trước khi thực hiện thanh toán");
        }

        PaymentProperties.VietQr vietqr = paymentProperties.getVietqr();
        if (isBlank(vietqr.getBankCode()) || isBlank(vietqr.getAccountNumber())) {
            throw AppException.serviceUnavailable("Cổng thanh toán VietQR chưa được cấu hình");
        }

        boolean hasExam = req != null && req.getExamId() != null;
        boolean hasPackage = req != null && req.getPackageId() != null;
        if (hasExam == hasPackage) {
            throw AppException.validationFailed("Vui lòng chọn đúng 1 đề thi hoặc 1 gói đề thi");
        }

        OffsetDateTime now = OffsetDateTime.now();
        BigDecimal amount;
        String itemName;
        String description;

        if (hasExam) {
            Exam exam = examRepository.findByIdAndStatus(req.getExamId(), ExamStatus.PUBLISHED)
                    .orElseThrow(() -> AppException.notFound("Exam", req.getExamId()));
            if (exam.getPricingType() != ExamPricingType.PAID
                    || exam.getPrice() == null
                    || exam.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw AppException.validationFailed("Đề thi này không hỗ trợ mua lẻ");
            }
            if (entitlementService.hasExamAccess(userId, exam)) {
                throw AppException.conflict("Bạn đã sở hữu quyền truy cập đề thi này");
            }

            Optional<Transaction> existingPending = transactionRepository
                    .findFirstByUserIdAndExamIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                            userId, exam.getId(), TransactionStatus.PENDING, now);
            if (existingPending.isPresent()) {
                Transaction existingTx = existingPending.get();
                if (existingTx.getAmount().compareTo(exam.getPrice()) == 0) {
                    return toOrderResponse(existingTx, exam.getTitle());
                }
                transactionRepository.expirePendingTransactionById(
                        existingTx.getId(), TransactionStatus.PENDING, TransactionStatus.EXPIRED, now);
            }

            amount = exam.getPrice();
            itemName = exam.getTitle();
            description = truncate("Thanh toán đề thi " + exam.getExamCode(), MAX_DESCRIPTION_LEN);
        } else {
            ExamPackage pkg = examPackageRepository.findByIdAndIsActiveTrue(req.getPackageId())
                    .orElseThrow(() -> AppException.notFound("ExamPackage", req.getPackageId()));
            if (pkg.getPrice() == null || pkg.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw AppException.validationFailed("Gói đề thi chưa có giá hợp lệ");
            }
            if (packageExamRepository.findByPackageId(pkg.getId()).isEmpty()) {
                throw AppException.validationFailed("Gói đề thi chưa có đề nào được gán");
            }

            Optional<Transaction> existingPending = transactionRepository
                    .findFirstByUserIdAndPackageIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                            userId, pkg.getId(), TransactionStatus.PENDING, now);
            if (existingPending.isPresent()) {
                Transaction existingTx = existingPending.get();
                if (existingTx.getAmount().compareTo(pkg.getPrice()) == 0) {
                    return toOrderResponse(existingTx, pkg.getName());
                }
                transactionRepository.expirePendingTransactionById(
                        existingTx.getId(), TransactionStatus.PENDING, TransactionStatus.EXPIRED, now);
            }

            amount = pkg.getPrice();
            itemName = pkg.getName();
            description = truncate("Thanh toán gói " + pkg.getCode(), MAX_DESCRIPTION_LEN);
        }

        int ttlMinutes = Math.max(1, paymentProperties.getOrderTtlMinutes());
        String orderCode = generateUniqueOrderCode();
        String provider = normalizeProvider(paymentProperties.getProvider());

        Transaction tx = Transaction.builder()
                .transactionCode(orderCode)
                .userId(userId)
                .transactionType(TransactionType.PURCHASE)
                .amount(amount)
                .balanceBefore(BigDecimal.ZERO)
                .balanceAfter(BigDecimal.ZERO)
                .status(TransactionStatus.PENDING)
                .examId(hasExam ? req.getExamId() : null)
                .packageId(hasPackage ? req.getPackageId() : null)
                .description(description)
                .paymentMethod("VIETQR")
                .provider(provider)
                .expiresAt(now.plusMinutes(ttlMinutes))
                .build();

        Transaction saved = transactionRepository.save(tx);
        log.info("Created VietQR order code={} userId={} amount={} provider={}",
                orderCode, userId, amount, provider);
        return toOrderResponse(saved, itemName);
    }

    @Override
    @Transactional
    public PaymentOrderResponse getOrderStatus(Long userId, String orderCode) {
        String normalizedCode = normalizeCode(orderCode);
        Transaction tx = transactionRepository.findByTransactionCode(normalizedCode)
                .filter(t -> t.getUserId().equals(userId))
                .orElseThrow(() -> AppException.notFound("PaymentOrder", normalizedCode));

        OffsetDateTime now = OffsetDateTime.now();
        if (tx.getStatus() == TransactionStatus.PENDING
                && tx.getExpiresAt() != null
                && !tx.getExpiresAt().isAfter(now)) {
            int updated = transactionRepository.expireOverduePendingTransactionById(
                    tx.getId(), TransactionStatus.PENDING, TransactionStatus.EXPIRED, now);
            if (updated > 0) {
                tx.setStatus(TransactionStatus.EXPIRED);
            } else {
                tx = transactionRepository.findByTransactionCode(normalizedCode)
                        .filter(t -> t.getUserId().equals(userId))
                        .orElse(tx);
            }
        }

        return toOrderResponse(tx, resolveItemName(tx));
    }

    @Override
    @Transactional
    public PaymentOrderResponse cancelOrder(Long userId, String orderCode) {
        String normalizedCode = normalizeCode(orderCode);
        Transaction tx = transactionRepository.findByTransactionCodeForUpdate(normalizedCode)
                .filter(t -> t.getUserId().equals(userId))
                .orElseThrow(() -> AppException.notFound("PaymentOrder", normalizedCode));

        if (tx.getStatus() != TransactionStatus.PENDING) {
            throw AppException.conflict("Chỉ có thể hủy đơn hàng đang chờ thanh toán (hiện tại: " + tx.getStatus() + ")");
        }

        tx.setStatus(TransactionStatus.FAILED);
        tx.setDescription(appendNote(tx.getDescription(), "[USER_CANCELLED]"));
        Transaction saved = transactionRepository.save(tx);
        log.info("Cancelled VietQR order code={} userId={}", normalizedCode, userId);
        return toOrderResponse(saved, resolveItemName(saved));
    }

    @Override
    public WebhookProcessResponse handleSepayWebhookRaw(String authorizationHeader, String rawBody) {
        verifySepayAuth(authorizationHeader);
        SepayWebhookPayload payload = parseJson(rawBody, SepayWebhookPayload.class);
        return processSepayPayload(payload, rawBody);
    }

    @Override
    public WebhookProcessResponse handleCassoWebhookRaw(String secureTokenHeader, String rawBody) {
        verifyCassoAuth(secureTokenHeader);
        CassoWebhookPayload payload = parseJson(rawBody, CassoWebhookPayload.class);
        return processCassoPayload(payload, rawBody);
    }

    @Override
    public WebhookProcessResponse handleSepayWebhook(
            String authorizationHeader,
            SepayWebhookPayload payload,
            String rawBody) {
        verifySepayAuth(authorizationHeader);
        return processSepayPayload(payload, rawBody);
    }

    @Override
    public WebhookProcessResponse handleCassoWebhook(
            String secureTokenHeader,
            CassoWebhookPayload payload,
            String rawBody) {
        verifyCassoAuth(secureTokenHeader);
        return processCassoPayload(payload, rawBody);
    }

    private void verifySepayAuth(String authorizationHeader) {
        String configuredKey = paymentProperties.getSepay().getApiKey();
        if (isBlank(configuredKey) || !matchesBearerApiKey(authorizationHeader, configuredKey)) {
            throw AppException.unauthorized("Invalid SePay webhook credentials");
        }
    }

    private void verifyCassoAuth(String secureTokenHeader) {
        String configuredToken = paymentProperties.getCasso().getSecureToken();
        if (isBlank(configuredToken) || !constantTimeEquals(secureTokenHeader, configuredToken.trim())) {
            throw AppException.unauthorized("Invalid Casso webhook credentials");
        }
    }

    private <T> T parseJson(String rawBody, Class<T> type) {
        if (rawBody == null || rawBody.isBlank()) {
            return null;
        }
        ObjectMapper mapper = objectMapper != null ? objectMapper : DEFAULT_OBJECT_MAPPER;
        try {
            return mapper.readValue(rawBody, type);
        } catch (JsonProcessingException ex) {
            throw AppException.badRequest("Invalid webhook JSON payload");
        }
    }

    private WebhookProcessResponse processSepayPayload(SepayWebhookPayload payload, String rawBody) {
        if (payload == null || !"in".equalsIgnoreCase(trimToNull(payload.getTransferType()))) {
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .reason("ignored_non_incoming")
                    .processedCount(0)
                    .build();
        }

        String providerTxId = payload.getId() != null
                ? String.valueOf(payload.getId())
                : trimToNull(payload.getReferenceCode());
        String combinedContent = combine(payload.getContent(), payload.getDescription());

        try {
            return executeInNewTransaction(() -> processIncomingTransfer(
                    "SEPAY",
                    providerTxId,
                    payload.getCode(),
                    combinedContent,
                    payload.getTransferAmount(),
                    payload.getAccountNumber(),
                    payload.getReferenceCode(),
                    rawBody));
        } catch (DataIntegrityViolationException ex) {
            if (!isDuplicateProviderTxViolation(ex)) {
                throw ex;
            }
            log.warn("Duplicate SePay webhook detected via constraint for providerTxId={}: {}",
                    providerTxId, ex.getMessage());
            return ignored("already_processed");
        }
    }

    private WebhookProcessResponse processCassoPayload(CassoWebhookPayload payload, String rawBody) {
        if (payload == null || payload.getData() == null || payload.getData().isEmpty()) {
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .reason("empty_data")
                    .processedCount(0)
                    .build();
        }

        int processedCount = 0;
        String lastOrderCode = null;
        String lastStatus = null;
        for (CassoWebhookPayload.CassoTransactionItem item : payload.getData()) {
            if (item == null) {
                continue;
            }
            String providerTxId = item.getId() != null
                    ? String.valueOf(item.getId())
                    : trimToNull(item.getTid());
            String account = !isBlank(item.getBankSubAccId()) ? item.getBankSubAccId() : item.getSubAccId();
            String itemRawJson = serializeItemJson(item, rawBody);
            try {
                WebhookProcessResponse itemResult = executeInNewTransaction(() -> processIncomingTransfer(
                        "CASSO",
                        providerTxId,
                        null,
                        item.getDescription(),
                        item.getAmount(),
                        account,
                        item.getTid(),
                        itemRawJson));
                if (itemResult.isProcessed()) {
                    processedCount++;
                    lastOrderCode = itemResult.getOrderCode();
                    lastStatus = itemResult.getStatus();
                } else if (lastOrderCode == null && itemResult.getOrderCode() != null) {
                    lastOrderCode = itemResult.getOrderCode();
                    lastStatus = itemResult.getStatus();
                }
            } catch (DataIntegrityViolationException ex) {
                if (!isDuplicateProviderTxViolation(ex)) {
                    throw ex;
                }
                log.warn("Casso item already processed providerTxId={} tid={}: {}",
                        providerTxId, item.getTid(), ex.getMessage());
            }
        }

        return WebhookProcessResponse.builder()
                .success(true)
                .processed(processedCount > 0)
                .status(lastStatus)
                .orderCode(lastOrderCode)
                .reason(processedCount > 0 ? "completed" : "no_matching_orders")
                .processedCount(processedCount)
                .build();
    }

    private WebhookProcessResponse executeInNewTransaction(Supplier<WebhookProcessResponse> action) {
        if (transactionManager == null) {
            return action.get();
        }
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template.execute(status -> action.get());
    }

    @Override
    @Transactional
    public TransactionResponse adminApproveTransaction(Long adminUserId, Long transactionId, String note) {
        Transaction tx = transactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> AppException.notFound("Transaction", transactionId));

        if (tx.getStatus() != TransactionStatus.PENDING
                && tx.getStatus() != TransactionStatus.MANUAL_REVIEW
                && tx.getStatus() != TransactionStatus.EXPIRED) {
            throw AppException.conflict("Không thể duyệt giao dịch ở trạng thái " + tx.getStatus());
        }

        TransactionStatus previousStatus = tx.getStatus();
        OffsetDateTime now = OffsetDateTime.now();
        tx.setStatus(TransactionStatus.COMPLETED);
        tx.setPaidAt(now);
        String adminNote = !isBlank(note) ? "[ADMIN_APPROVED: " + note.trim() + "]" : "[ADMIN_APPROVED]";
        tx.setDescription(appendNote(tx.getDescription(), adminNote));
        Transaction saved = transactionRepository.save(tx);

        grantEntitlementForTransaction(saved, adminUserId);
        log.info("Admin {} approved transaction id={} code={}", adminUserId, saved.getId(), saved.getTransactionCode());
        recordAudit(
                adminUserId,
                AuditAction.APPROVE_TX,
                "TRANSACTION",
                saved.getId(),
                Map.of("status", previousStatus.name(), "transactionCode", saved.getTransactionCode()),
                Map.of("status", TransactionStatus.COMPLETED.name(), "transactionCode", saved.getTransactionCode(),
                        "amount", saved.getAmount() != null ? saved.getAmount().toPlainString() : "0"),
                !isBlank(note) ? note.trim() : "Admin duyệt giao dịch thủ công"
        );
        return toTransactionResponse(saved);
    }

    @Override
    @Transactional
    public TransactionResponse adminRejectTransaction(Long adminUserId, Long transactionId, String note) {
        Transaction tx = transactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> AppException.notFound("Transaction", transactionId));

        if (tx.getStatus() != TransactionStatus.PENDING && tx.getStatus() != TransactionStatus.MANUAL_REVIEW) {
            throw AppException.conflict("Không thể từ chối giao dịch ở trạng thái " + tx.getStatus());
        }

        TransactionStatus previousStatus = tx.getStatus();
        tx.setStatus(TransactionStatus.FAILED);
        String adminNote = !isBlank(note) ? "[ADMIN_REJECTED: " + note.trim() + "]" : "[ADMIN_REJECTED]";
        tx.setDescription(appendNote(tx.getDescription(), adminNote));
        Transaction saved = transactionRepository.save(tx);

        log.info("Admin {} rejected transaction id={} code={}", adminUserId, saved.getId(), saved.getTransactionCode());
        recordAudit(
                adminUserId,
                AuditAction.REJECT_TX,
                "TRANSACTION",
                saved.getId(),
                Map.of("status", previousStatus.name(), "transactionCode", saved.getTransactionCode()),
                Map.of("status", TransactionStatus.FAILED.name(), "transactionCode", saved.getTransactionCode()),
                !isBlank(note) ? note.trim() : "Admin từ chối giao dịch"
        );
        return toTransactionResponse(saved);
    }

    private WebhookProcessResponse processIncomingTransfer(
            String provider,
            String providerTxId,
            String codeHint,
            String content,
            BigDecimal amount,
            String accountNumber,
            String referenceCode,
            String rawBody) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return ignored("non_positive_amount");
        }

        String configuredAccount = normalizeDigits(paymentProperties.getVietqr().getAccountNumber());
        String incomingAccount = normalizeDigits(accountNumber);
        if (!configuredAccount.isEmpty() && (incomingAccount.isEmpty() || !configuredAccount.equals(incomingAccount))) {
            log.warn("Webhook {} account mismatch: expected {}, got {}", provider, configuredAccount, incomingAccount);
            return ignored("account_mismatch");
        }

        if (providerTxId != null
                && ((paymentWebhookEventRepository != null
                        && paymentWebhookEventRepository.existsByProviderAndProviderTxId(provider, providerTxId))
                    || transactionRepository.existsByProviderAndProviderTxId(provider, providerTxId))) {
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .reason("already_processed")
                    .processedCount(0)
                    .build();
        }

        String orderCode = extractOrderCode(codeHint, content);
        if (orderCode == null) {
            log.warn("Webhook {} unmatched transfer (no_order_code): providerTxId={} amount={} ref={} content={}",
                    provider, providerTxId, amount, referenceCode, truncate(content, 200));
            return ignored("no_order_code");
        }

        Optional<Transaction> maybeTx = transactionRepository.findByTransactionCodeForUpdate(orderCode);
        if (maybeTx.isEmpty()) {
            log.warn("Webhook {} unmatched transfer (order_not_found): orderCode={} providerTxId={} amount={} ref={}",
                    provider, orderCode, providerTxId, amount, referenceCode);
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .orderCode(orderCode)
                    .reason("order_not_found")
                    .processedCount(0)
                    .build();
        }

        Transaction tx = maybeTx.get();
        if (tx.getStatus() == TransactionStatus.COMPLETED) {
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .status("COMPLETED")
                    .orderCode(orderCode)
                    .reason("already_completed")
                    .processedCount(0)
                    .build();
        }
        if (tx.getStatus() == TransactionStatus.REFUNDED) {
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .status("REFUNDED")
                    .orderCode(orderCode)
                    .reason("already_refunded")
                    .processedCount(0)
                    .build();
        }

        TransactionStatus priorStatusForAudit = tx.getStatus();
        long receivedVnd = amount.setScale(0, RoundingMode.HALF_UP).longValue();
        if (providerTxId != null && paymentWebhookEventRepository != null) {
            paymentWebhookEventRepository.saveAndFlush(PaymentWebhookEvent.builder()
                    .provider(provider)
                    .providerTxId(providerTxId)
                    .transactionId(tx.getId())
                    .amountVnd(receivedVnd)
                    .rawPayload(truncate(rawBody, MAX_RAW_PAYLOAD_LEN))
                    .build());
        }
        tx.setReceivedAmount(tx.getReceivedAmount() == null
                ? receivedVnd
                : tx.getReceivedAmount() + receivedVnd);

        if (isBlank(tx.getProviderTxId()) && providerTxId != null) {
            tx.setProvider(provider);
            tx.setProviderTxId(providerTxId);
        } else if (isBlank(tx.getProvider())) {
            tx.setProvider(provider);
        }
        if (!isBlank(referenceCode)) {
            String trimmedRef = referenceCode.trim();
            if (isBlank(tx.getExternalRef())) {
                tx.setExternalRef(truncate(trimmedRef, 255));
            } else if (!tx.getExternalRef().contains(trimmedRef)) {
                tx.setExternalRef(truncate(tx.getExternalRef() + "," + trimmedRef, 255));
            }
        }
        if (!isBlank(rawBody)) {
            tx.setRawPayload(appendRawPayload(tx.getRawPayload(), rawBody));
        }

        if (amount.compareTo(tx.getAmount()) < 0) {
            tx.setStatus(TransactionStatus.MANUAL_REVIEW);
            tx.setDescription(appendNote(
                    tx.getDescription(),
                    "[UNDERPAID: received=" + amount.toPlainString() + ", expected=" + tx.getAmount().toPlainString() + "]"));
            transactionRepository.save(tx);
            log.warn("Webhook {} underpayment for order={} received={} expected={}",
                    provider, orderCode, amount, tx.getAmount());
            recordWebhookManualReviewAudit(tx, priorStatusForAudit, provider, providerTxId, receivedVnd, "underpayment");
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .status("MANUAL_REVIEW")
                    .orderCode(orderCode)
                    .reason("underpayment")
                    .processedCount(0)
                    .build();
        }

        OffsetDateTime now = OffsetDateTime.now();
        boolean isExpired = tx.getStatus() == TransactionStatus.EXPIRED
                || (tx.getStatus() == TransactionStatus.PENDING
                        && tx.getExpiresAt() != null
                        && !tx.getExpiresAt().isAfter(now));
        if (tx.getStatus() == TransactionStatus.FAILED
                || tx.getStatus() == TransactionStatus.MANUAL_REVIEW
                || isExpired) {
            TransactionStatus priorStatus = tx.getStatus();
            tx.setStatus(TransactionStatus.MANUAL_REVIEW);
            String note = isExpired
                    ? "[PAID_AFTER_EXPIRED] [received=" + amount.toPlainString() + "]"
                    : "[PAID_ON_" + priorStatus + "] [received=" + amount.toPlainString() + "]";
            tx.setDescription(appendNote(tx.getDescription(), note));
            transactionRepository.save(tx);
            log.warn("Webhook {} received transfer for {} order={} (expired={}); marked MANUAL_REVIEW",
                    provider, priorStatus, orderCode, isExpired);
            recordWebhookManualReviewAudit(tx, priorStatus, provider, providerTxId, receivedVnd,
                    isExpired ? "paid_after_expired" : "manual_review_required");
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .status("MANUAL_REVIEW")
                    .orderCode(orderCode)
                    .reason(isExpired ? "paid_after_expired" : "manual_review_required")
                    .processedCount(0)
                    .build();
        }

        if (!isOrderTargetSellable(tx)) {
            tx.setStatus(TransactionStatus.MANUAL_REVIEW);
            tx.setDescription(appendNote(tx.getDescription(), "[ITEM_UNAVAILABLE] [received=" + amount.toPlainString() + "]"));
            transactionRepository.save(tx);
            log.warn("Webhook {} target item no longer sellable for order={}; marked MANUAL_REVIEW",
                    provider, orderCode);
            recordWebhookManualReviewAudit(tx, priorStatusForAudit, provider, providerTxId, receivedVnd, "item_unavailable");
            return WebhookProcessResponse.builder()
                    .success(true)
                    .processed(false)
                    .status("MANUAL_REVIEW")
                    .orderCode(orderCode)
                    .reason("manual_review_required")
                    .processedCount(0)
                    .build();
        }

        tx.setStatus(TransactionStatus.COMPLETED);
        tx.setPaidAt(now);
        Transaction saved = transactionRepository.saveAndFlush(tx);

        grantEntitlementForTransaction(saved, null);
        log.info("Webhook {} completed order={} amount={} userId={}",
                provider, orderCode, amount, saved.getUserId());
        Map<String, Object> newVal = new LinkedHashMap<>();
        newVal.put("status", TransactionStatus.COMPLETED.name());
        newVal.put("transactionCode", orderCode);
        newVal.put("provider", provider);
        if (providerTxId != null) newVal.put("providerTxId", providerTxId);
        newVal.put("receivedAmount", receivedVnd);
        recordAudit(
                null,
                AuditAction.APPROVE_TX,
                "TRANSACTION",
                saved.getId(),
                Map.of("status", priorStatusForAudit.name()),
                newVal,
                "Webhook " + provider + " tự động xác nhận giao dịch"
        );

        return WebhookProcessResponse.builder()
                .success(true)
                .processed(true)
                .status("COMPLETED")
                .orderCode(orderCode)
                .reason("completed")
                .processedCount(1)
                .build();
    }

    private boolean isOrderTargetSellable(Transaction tx) {
        if (tx.getUserId() == null || userRepository.findById(tx.getUserId())
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .isEmpty()) {
            return false;
        }
        if (tx.getExamId() != null) {
            return examRepository.findByIdAndStatus(tx.getExamId(), ExamStatus.PUBLISHED)
                    .filter(e -> e.getPricingType() == ExamPricingType.PAID)
                    .isPresent();
        }
        if (tx.getPackageId() != null) {
            return examPackageRepository.findByIdAndIsActiveTrue(tx.getPackageId()).isPresent()
                    && !packageExamRepository.findByPackageId(tx.getPackageId()).isEmpty();
        }
        return false;
    }

    private void grantEntitlementForTransaction(Transaction tx, Long grantedBy) {
        if (tx.getExamId() != null) {
            entitlementService.grantExamAccess(
                    tx.getUserId(),
                    tx.getExamId(),
                    tx.getId(),
                    null,
                    grantedBy,
                    null,
                    null);
        } else if (tx.getPackageId() != null) {
            entitlementService.grantPackageAccess(
                    tx.getUserId(),
                    tx.getPackageId(),
                    tx.getId(),
                    grantedBy,
                    null,
                    null);
        }
    }

    private PaymentOrderResponse toOrderResponse(Transaction tx, String itemName) {
        PaymentProperties.VietQr vietqr = paymentProperties.getVietqr();
        String qrUrl = tx.getStatus() == TransactionStatus.PENDING
                ? buildQrUrl(vietqr, tx.getAmount(), tx.getTransactionCode())
                : null;
        return PaymentOrderResponse.builder()
                .transactionId(tx.getId())
                .orderCode(tx.getTransactionCode())
                .amount(tx.getAmount())
                .status(tx.getStatus())
                .examId(tx.getExamId())
                .packageId(tx.getPackageId())
                .itemName(itemName)
                .paymentMethod(tx.getPaymentMethod())
                .provider(tx.getProvider())
                .bankCode(vietqr.getBankCode())
                .accountNumber(vietqr.getAccountNumber())
                .accountName(vietqr.getAccountName())
                .transferContent(tx.getTransactionCode())
                .qrImageUrl(qrUrl)
                .expiresAt(tx.getExpiresAt())
                .paidAt(tx.getPaidAt())
                .createdAt(tx.getCreatedAt())
                .build();
    }

    private String resolveItemName(Transaction tx) {
        if (tx.getExamId() != null) {
            return examRepository.findById(tx.getExamId())
                    .map(Exam::getTitle)
                    .orElse(tx.getDescription());
        }
        if (tx.getPackageId() != null) {
            return examPackageRepository.findById(tx.getPackageId())
                    .map(ExamPackage::getName)
                    .orElse(tx.getDescription());
        }
        return tx.getDescription();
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

    private String generateUniqueOrderCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(ORDER_PREFIX.length() + RANDOM_SUFFIX_LENGTH);
            sb.append(ORDER_PREFIX);
            for (int i = 0; i < RANDOM_SUFFIX_LENGTH; i++) {
                sb.append(CODE_ALPHABET.charAt(secureRandom.nextInt(CODE_ALPHABET.length())));
            }
            String candidate = sb.toString();
            if (transactionRepository.findByTransactionCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Không thể sinh mã đơn hàng duy nhất");
    }

    private static String buildQrUrl(
            PaymentProperties.VietQr vietqr,
            BigDecimal amount,
            String orderCode) {
        String base = !isBlank(vietqr.getQrBaseUrl())
                ? vietqr.getQrBaseUrl().replaceAll("/+$", "")
                : "https://img.vietqr.io/image";
        String template = !isBlank(vietqr.getTemplate()) ? vietqr.getTemplate().trim() : "compact2";
        String amountStr = amount.setScale(0, RoundingMode.HALF_UP).toPlainString();

        StringBuilder url = new StringBuilder();
        url.append(base)
                .append('/')
                .append(vietqr.getBankCode().trim())
                .append('-')
                .append(vietqr.getAccountNumber().trim())
                .append('-')
                .append(template)
                .append(".png?amount=")
                .append(amountStr)
                .append("&addInfo=")
                .append(encodeUrl(orderCode));
        if (!isBlank(vietqr.getAccountName())) {
            url.append("&accountName=").append(encodeUrl(vietqr.getAccountName().trim()));
        }
        return url.toString();
    }

    private static String encodeUrl(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String extractOrderCode(String codeHint, String content) {
        String fromHint = matchOrderCode(codeHint);
        if (fromHint != null) {
            return fromHint;
        }
        return matchOrderCode(content);
    }

    private static String matchOrderCode(String text) {
        if (isBlank(text)) {
            return null;
        }
        String upper = text.toUpperCase(Locale.ROOT);
        Matcher m = ORDER_CODE_PATTERN.matcher(upper);
        if (m.find()) {
            return m.group(1);
        }
        Matcher fallback = FALLBACK_ORDER_CODE_PATTERN.matcher(upper);
        return fallback.find() ? fallback.group(1) : null;
    }

    private static boolean matchesBearerApiKey(String authHeader, String expectedApiKey) {
        if (isBlank(authHeader) || isBlank(expectedApiKey)) {
            return false;
        }
        String trimmed = authHeader.trim();
        if (trimmed.length() < 7 || !trimmed.regionMatches(true, 0, "Apikey ", 0, 7)) {
            return false;
        }
        String providedKey = trimmed.substring(7).trim();
        return constantTimeEquals(providedKey, expectedApiKey.trim());
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isDuplicateProviderTxViolation(DataIntegrityViolationException ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            String msg = cursor.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("uq_transactions_provider_tx_id")
                        || lower.contains("uq_payment_webhook_events_provider_tx")) {
                    return true;
                }
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private String serializeItemJson(CassoWebhookPayload.CassoTransactionItem item, String fallbackRaw) {
        ObjectMapper mapper = objectMapper != null ? objectMapper : DEFAULT_OBJECT_MAPPER;
        try {
            return mapper.writeValueAsString(item);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to serialize individual Casso item JSON, falling back to truncated raw payload: {}",
                    ex.getMessage());
            return fallbackRaw;
        }
    }

    private String appendRawPayload(String existing, String incoming) {
        String trimmedIncoming = incoming.trim();
        if (isBlank(existing)) {
            return truncate(trimmedIncoming, MAX_RAW_PAYLOAD_LEN);
        }
        String combined = existing + "\n---\n" + trimmedIncoming;
        if (combined.length() <= MAX_RAW_PAYLOAD_LEN) {
            return combined;
        }
        return combined.substring(combined.length() - MAX_RAW_PAYLOAD_LEN);
    }

    private void recordWebhookManualReviewAudit(
            Transaction tx,
            TransactionStatus priorStatus,
            String provider,
            String providerTxId,
            long receivedVnd,
            String reason
    ) {
        Map<String, Object> newVal = new LinkedHashMap<>();
        newVal.put("status", TransactionStatus.MANUAL_REVIEW.name());
        newVal.put("transactionCode", tx.getTransactionCode());
        newVal.put("provider", provider);
        if (providerTxId != null) newVal.put("providerTxId", providerTxId);
        newVal.put("receivedAmount", receivedVnd);
        newVal.put("reason", reason);
        recordAudit(
                null,
                AuditAction.UPDATE,
                "TRANSACTION",
                tx.getId(),
                Map.of("status", priorStatus != null ? priorStatus.name() : ""),
                newVal,
                "Webhook " + provider + " chuyển giao dịch sang MANUAL_REVIEW (" + reason + ")"
        );
    }

    private void recordAudit(
            Long actorUserId,
            AuditAction action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValue,
            Map<String, Object> newValue,
            String description
    ) {
        if (auditLogService != null) {
            auditLogService.record(actorUserId, action, entityType, entityId, oldValue, newValue, description);
        }
    }

    private static String normalizeProvider(String provider) {
        if ("CASSO".equalsIgnoreCase(trimToNull(provider))) {
            return "CASSO";
        }
        return "SEPAY";
    }

    private static String normalizeCode(String orderCode) {
        return orderCode == null ? "" : orderCode.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeDigits(String input) {
        return input == null ? "" : input.replaceAll("\\D+", "");
    }

    private static String combine(String a, String b) {
        if (isBlank(a)) return b;
        if (isBlank(b)) return a;
        return a + " " + b;
    }

    private static String appendNote(String existing, String note) {
        String base = isBlank(existing) ? "" : existing.trim() + " ";
        return truncate(base + note, MAX_DESCRIPTION_LEN);
    }

    private static String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String trimmed = s.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static WebhookProcessResponse ignored(String reason) {
        return WebhookProcessResponse.builder()
                .success(true)
                .processed(false)
                .reason(reason)
                .processedCount(0)
                .build();
    }
}
