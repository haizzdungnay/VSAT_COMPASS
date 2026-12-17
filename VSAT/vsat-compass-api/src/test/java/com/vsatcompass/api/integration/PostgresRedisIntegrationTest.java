package com.vsatcompass.api.integration;

import com.vsatcompass.api.dto.request.AuthRequest;
import com.vsatcompass.api.dto.request.CreatePaymentOrderRequest;
import com.vsatcompass.api.dto.request.CreateQuestionRequest;
import com.vsatcompass.api.dto.request.SepayWebhookPayload;
import com.vsatcompass.api.dto.request.SessionRequest;
import com.vsatcompass.api.dto.request.UpdateQuestionRequest;
import com.vsatcompass.api.dto.response.AuthResponse;
import com.vsatcompass.api.dto.response.PaymentOrderResponse;
import com.vsatcompass.api.dto.response.QuestionResponse;
import com.vsatcompass.api.dto.response.SessionResponse;
import com.vsatcompass.api.dto.response.WebhookProcessResponse;
import com.vsatcompass.api.entity.AuditLog;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionMatchingItem;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.SessionAnswer;
import com.vsatcompass.api.entity.Subject;
import com.vsatcompass.api.entity.Topic;
import com.vsatcompass.api.entity.Transaction;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.entity.enums.CognitiveLevel;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.entity.enums.UserRole;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.repository.AuditLogRepository;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamVariantQuestionRepository;
import com.vsatcompass.api.repository.PaymentWebhookEventRepository;
import com.vsatcompass.api.repository.QuestionMatchingItemRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.SessionAnswerRepository;
import com.vsatcompass.api.repository.SubjectRepository;
import com.vsatcompass.api.repository.TopicRepository;
import com.vsatcompass.api.repository.TransactionRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.repository.UserScoreAggregate;
import com.vsatcompass.api.security.filter.RateLimitFilter;
import com.vsatcompass.api.service.AuditLogService;
import com.vsatcompass.api.service.AuthService;
import com.vsatcompass.api.service.GoogleTokenVerifier;
import com.vsatcompass.api.service.PaymentService;
import com.vsatcompass.api.service.QuestionService;
import com.vsatcompass.api.service.SessionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Full-stack integration test against real PostgreSQL 17 + Flyway V0..V25 + Hibernate ddl-auto=validate + Redis 7.
 * Enabled automatically in CI via RUN_PG_IT=true; skipped cleanly on local runs without Docker services.
 */
@SpringBootTest
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "RUN_PG_IT", matches = "true")
@DisplayName("P1-6: PostgreSQL 17 + Flyway V0..V25 + Redis 7 Real Integration Suite")
class PostgresRedisIntegrationTest {

    private static final String DUMMY_BCRYPT = "$2a$10$dummyHashForIntegrationTestOnly0000000000000000000000";

    @Autowired
    private AuthService authService;

    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private QuestionService questionService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ExamSessionRepository examSessionRepository;

    @Autowired
    private SessionAnswerRepository sessionAnswerRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private TopicRepository topicRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private QuestionOptionRepository questionOptionRepository;

    @Autowired
    private QuestionMatchingItemRepository questionMatchingItemRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private ExamQuestionRepository examQuestionRepository;

    @Autowired
    private ExamVariantQuestionRepository examVariantQuestionRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private PaymentWebhookEventRepository paymentWebhookEventRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private GoogleTokenVerifier googleTokenVerifier;

    @Test
    @DisplayName("1. Spring Boot boots cleanly with Flyway V0..V25 and Hibernate ddl-auto=validate")
    void contextLoadsWithFlywayAndHibernateValidate() {
        assertThat(userRepository).isNotNull();
        assertThat(examSessionRepository).isNotNull();
        assertThat(stringRedisTemplate.getConnectionFactory()).isNotNull();
        try (var connection = stringRedisTemplate.getConnectionFactory().getConnection()) {
            assertThat(connection.ping()).isEqualTo("PONG");
        }
    }

    @Test
    @DisplayName("2. First-time loginWithGoogle commits new user before writing audit_logs (zero FK/UnexpectedRollbackException)")
    void firstTimeGoogleLogin_persistsUserAndAuditLogCleanly() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "google-it-" + suffix + "@example.com";
        String sub = "google-sub-it-" + suffix;

        when(googleTokenVerifier.verify("it-google-token-" + suffix)).thenReturn(
                new GoogleTokenVerifier.GoogleUserClaims(
                        sub,
                        email,
                        "Integration Google User",
                        "https://lh3.googleusercontent.com/it-avatar.png",
                        true
                )
        );

        AuthRequest.GoogleLogin request = new AuthRequest.GoogleLogin();
        request.setIdToken("it-google-token-" + suffix);
        request.setDeviceInfo("CI-Integration");

        AuthResponse.TokenPair pair = authService.loginWithGoogle(request);
        assertThat(pair.getAccessToken()).isNotBlank();
        assertThat(pair.getRefreshToken()).isNotBlank();

        User persisted = userRepository.findByEmail(email).orElseThrow();
        assertThat(persisted.getGoogleSub()).isEqualTo(sub);

        List<AuditLog> matchingAudits = auditLogRepository.findAll().stream()
                .filter(a -> persisted.getId().equals(a.getActorUserId())
                        && a.getAction() == AuditAction.LOGIN
                        && "USER".equals(a.getEntityType()))
                .toList();
        assertThat(matchingAudits).isNotEmpty();
    }

    @Test
    @DisplayName("3. AuditLogServiceImpl isolates real PostgreSQL FK violation inside REQUIRES_NEW without rolling back outer transaction")
    void auditLogFailure_doesNotRollbackOuterBusinessTransaction() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "outer-tx-it-" + suffix + "@example.com";

        TransactionTemplate outerTx = new TransactionTemplate(transactionManager);
        Long savedUserId = outerTx.execute(status -> {
            User user = User.builder()
                    .email(email)
                    .passwordHash(DUMMY_BCRYPT)
                    .fullName("Outer Tx User")
                    .role(UserRole.STUDENT)
                    .status(UserStatus.ACTIVE)
                    .emailVerified(true)
                    .build();
            user = userRepository.saveAndFlush(user);

            // Force a REAL PostgreSQL FK violation (user_id references users(id)) inside REQUIRES_NEW
            auditLogService.record(
                    999_999_999L,
                    AuditAction.UPDATE,
                    "USER",
                    user.getId(),
                    null,
                    Map.of("test", "fk-failure-isolation"),
                    "Forced FK violation inside outer tx"
            );
            return user.getId();
        });

        assertThat(savedUserId).isNotNull();
        assertThat(userRepository.findById(savedUserId)).isPresent();
    }

    @Test
    @DisplayName("4. Native PostgreSQL ExamSessionRepository CTE leaderboard, timeout, lock, and JPQL queries execute without SQL errors")
    void nativePostgresQueries_executeCleanly() {
        OffsetDateTime now = OffsetDateTime.now();

        List<UserScoreAggregate> globalBoard =
                examSessionRepository.aggregateScoresByUser(20);
        assertThat(globalBoard).isNotNull();

        List<UserScoreAggregate> subjectBoard =
                examSessionRepository.aggregateScoresByUserAndSubject(1L, 20);
        assertThat(subjectBoard).isNotNull();

        assertThat(examSessionRepository.findUserLeaderboardRank(999_999_999L)).isEmpty();

        List<Long> expired = examSessionRepository.findExpiredInProgressSessionIds(
                now.minusMinutes(2),
                now.minusHours(24),
                PageRequest.of(0, 50)
        );
        assertThat(expired).isNotNull();

        boolean locked = examSessionRepository.isQuestionLockedForUser(999_999_999L, 999_999_999L);
        assertThat(locked).isFalse();

        assertThat(questionRepository.findAccessiblePracticeQuestionsForUser(
                999_999_999L, null, null, "MEDIUM", List.of("PUBLISHED"), 10)).isNotNull();
        assertThat(examRepository.findIdsByKeyword("vsat\\_math")).isNotNull();
        assertThat(userRepository.findIdsByKeyword("google-it")).isNotNull();
        assertThat(examVariantQuestionRepository.countByVariantIds(List.of(999_999_999L))).isNotNull();
    }

    @Test
    @DisplayName("5. RateLimitFilter executes Redis Lua INCR + PEXPIRE script with positive TTL")
    void rateLimitFilter_executesRedisLuaWithPositiveTtl() throws Exception {
        String testIp = "198.51.100." + (10 + Math.abs(UUID.randomUUID().hashCode() % 200));
        String redisKey = "vsat:rl:update_profile:" + testIp;

        try {
            stringRedisTemplate.delete(redisKey);

            MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/auth/me");
            request.setServletPath("/auth/me");
            request.setRemoteAddr(testIp);
            MockHttpServletResponse response = new MockHttpServletResponse();

            rateLimitFilter.doFilter(request, response, new MockFilterChain());

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(stringRedisTemplate.opsForValue().get(redisKey)).isEqualTo("1");
            Long ttlMs = stringRedisTemplate.getExpire(redisKey, TimeUnit.MILLISECONDS);
            assertThat(ttlMs).isNotNull().isGreaterThan(0L);
        } finally {
            stringRedisTemplate.delete(redisKey);
        }
    }

    @Test
    @DisplayName("6. P1-1: submitAnswer followed by clientSubmit replaces session_answers without unique constraint violation")
    void submitAnswerThenClientSubmit_replacesSessionAnswersCleanly() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        User student = persistUser("sess-it-" + suffix.toLowerCase() + "@example.com", UserRole.STUDENT);
        Subject math = subjectRepository.findByCode("MATH").orElseThrow();
        Topic topic = persistTopic(math.getId(), "IT_SESS_TOPIC_" + suffix);

        Question question = questionRepository.save(Question.builder()
                .questionCode("Q-IT-SESS-" + suffix)
                .subjectId(math.getId())
                .topicId(topic.getId())
                .difficulty(Difficulty.MEDIUM)
                .cognitiveLevel(CognitiveLevel.APPLICATION)
                .questionType(QuestionType.SINGLE_CHOICE)
                .questionText("2 + 2 = ?")
                .status(QuestionStatus.PUBLISHED)
                .version(1)
                .createdBy(student.getId())
                .build());

        QuestionOption optA = questionOptionRepository.save(QuestionOption.builder()
                .questionId(question.getId()).optionLabel("A").optionText("4").isCorrect(true).displayOrder(1).build());
        QuestionOption optB = questionOptionRepository.save(QuestionOption.builder()
                .questionId(question.getId()).optionLabel("B").optionText("5").isCorrect(false).displayOrder(2).build());
        questionOptionRepository.save(QuestionOption.builder()
                .questionId(question.getId()).optionLabel("C").optionText("6").isCorrect(false).displayOrder(3).build());
        questionOptionRepository.save(QuestionOption.builder()
                .questionId(question.getId()).optionLabel("D").optionText("7").isCorrect(false).displayOrder(4).build());

        Exam exam = examRepository.save(Exam.builder()
                .examCode("EX_IT_SESS_" + suffix)
                .title("IT Session Exam " + suffix)
                .subjectId(math.getId())
                .questionCount(1)
                .durationMinutes(90)
                .difficulty(Difficulty.MEDIUM)
                .pricingType(ExamPricingType.FREE)
                .price(BigDecimal.ZERO)
                .status(ExamStatus.PUBLISHED)
                .createdBy(student.getId())
                .version(1)
                .totalAttempts(0)
                .build());

        examQuestionRepository.save(ExamQuestion.builder()
                .examId(exam.getId())
                .questionId(question.getId())
                .questionOrder(1)
                .maxRawScore(new BigDecimal("6.00"))
                .build());

        SessionRequest.StartSession startReq = new SessionRequest.StartSession();
        startReq.setExamId(exam.getId());
        startReq.setMode("MOCK_EXAM");
        startReq.setTotalQuestions(1);
        startReq.setDeviceType("WEB");
        SessionResponse.SessionInfo started = sessionService.startSession(student.getId(), startReq);
        Long sessionId = started.getId();

        // 1. Live answer autosave creates a session_answers row for (session_id, question_id)
        SessionRequest.SubmitAnswer liveAns = new SessionRequest.SubmitAnswer();
        liveAns.setQuestionId(question.getId());
        liveAns.setSelectedOptionId(optB.getId());
        liveAns.setTimeSpentSeconds(10);
        sessionService.submitAnswer(student.getId(), sessionId, liveAns);

        List<SessionAnswer> afterLive = sessionAnswerRepository.findBySessionId(sessionId);
        assertThat(afterLive).hasSize(1);
        assertThat(afterLive.get(0).getIsCorrect()).isFalse();

        // 2. Final clientSubmit bulk-deletes and inserts new IDENTITY rows without session_answers_session_id_question_id_key violation
        SessionRequest.ClientSubmit.ClientSubmitAnswer finalAns = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        finalAns.setQuestionId(question.getId());
        finalAns.setQuestionOrder(1);
        finalAns.setSelectedOptionId(optA.getId());
        SessionRequest.ClientSubmit clientSubmit = new SessionRequest.ClientSubmit();
        clientSubmit.setTotalQuestions(1);
        clientSubmit.setTimeSpentSeconds(45);
        clientSubmit.setAnswers(List.of(finalAns));

        SessionResponse.SessionInfo submitted = sessionService.clientSubmit(student.getId(), sessionId, clientSubmit);
        assertThat(submitted.getStatus()).isEqualTo(SessionStatus.SUBMITTED.name());
        assertThat(submitted.getCorrectCount()).isEqualTo(1);
        assertThat(submitted.getRawScore()).isEqualByComparingTo("6.00");
        assertThat(submitted.getScore()).isEqualByComparingTo("100.00");

        List<SessionAnswer> afterSubmit = sessionAnswerRepository.findBySessionId(sessionId);
        assertThat(afterSubmit).hasSize(1);
        assertThat(afterSubmit.get(0).getSelectedOptionId()).isEqualTo(optA.getId());
        assertThat(afterSubmit.get(0).getIsCorrect()).isTrue();
        assertThat(examSessionRepository.findById(sessionId).orElseThrow().getStatus())
                .isEqualTo(SessionStatus.SUBMITTED);
    }

    @Test
    @DisplayName("7. P1-1: QuestionService.update replaces MATCHING options and question_matching_items without unique constraint violation")
    void updateMatchingQuestion_replacesOptionsAndMatchingItemsCleanly() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        User admin = persistUser("q-match-it-" + suffix.toLowerCase() + "@example.com", UserRole.CONTENT_ADMIN);
        Subject math = subjectRepository.findByCode("MATH").orElseThrow();
        Topic topic = persistTopic(math.getId(), "IT_MATCH_TOPIC_" + suffix);

        CreateQuestionRequest createReq = CreateQuestionRequest.builder()
                .subjectId(math.getId())
                .topicId(topic.getId())
                .difficulty(Difficulty.MEDIUM)
                .questionType(QuestionType.MATCHING)
                .questionText("Ghép cột A với cột B (v1)")
                .options(List.of(
                        CreateQuestionRequest.OptionInput.builder().optionLabel("1").optionText("Mục 1 ⇄ A").isCorrect(true).displayOrder(1).build(),
                        CreateQuestionRequest.OptionInput.builder().optionLabel("2").optionText("Mục 2 ⇄ B").isCorrect(true).displayOrder(2).build(),
                        CreateQuestionRequest.OptionInput.builder().optionLabel("3").optionText("Mục 3 ⇄ C").isCorrect(true).displayOrder(3).build(),
                        CreateQuestionRequest.OptionInput.builder().optionLabel("4").optionText("Mục 4 ⇄ D").isCorrect(true).displayOrder(4).build()
                ))
                .build();

        QuestionResponse created = questionService.create(admin.getId(), createReq);
        assertThat(created.getId()).isNotNull();
        List<QuestionMatchingItem> initialItems =
                questionMatchingItemRepository.findByQuestionIdOrderByDisplayOrderAsc(created.getId());
        assertThat(initialItems).hasSize(4);
        assertThat(initialItems).extracting(QuestionMatchingItem::getCorrectChoiceKey)
                .containsExactly("A", "B", "C", "D");

        // Re-save with the SAME item keys (1..4) and display orders (1..4) -> must NOT hit uq(question_id, item_key)
        UpdateQuestionRequest updateReq = UpdateQuestionRequest.builder()
                .questionText("Ghép cột A với cột B (v2)")
                .options(List.of(
                        UpdateQuestionRequest.OptionInput.builder().optionLabel("1").optionText("Mục mới 1 ⇄ D").isCorrect(true).displayOrder(1).build(),
                        UpdateQuestionRequest.OptionInput.builder().optionLabel("2").optionText("Mục mới 2 ⇄ C").isCorrect(true).displayOrder(2).build(),
                        UpdateQuestionRequest.OptionInput.builder().optionLabel("3").optionText("Mục mới 3 ⇄ B").isCorrect(true).displayOrder(3).build(),
                        UpdateQuestionRequest.OptionInput.builder().optionLabel("4").optionText("Mục mới 4 ⇄ A").isCorrect(true).displayOrder(4).build()
                ))
                .build();

        QuestionResponse updated = questionService.update(
                admin.getId(), UserRole.CONTENT_ADMIN.name(), created.getId(), updateReq);

        assertThat(updated.getVersion()).isEqualTo(2);
        assertThat(updated.getQuestionText()).isEqualTo("Ghép cột A với cột B (v2)");
        assertThat(updated.getOptions()).hasSize(4);

        List<QuestionMatchingItem> replacedItems =
                questionMatchingItemRepository.findByQuestionIdOrderByDisplayOrderAsc(created.getId());
        assertThat(replacedItems).hasSize(4);
        assertThat(replacedItems).extracting(QuestionMatchingItem::getCorrectChoiceKey)
                .containsExactly("D", "C", "B", "A");
    }

    @Test
    @DisplayName("8. V25: PaymentService split-payment webhook retry deduplication persists in payment_webhook_events without double-counting")
    void paymentSplitWebhookRetry_deduplicatedViaV25PaymentWebhookEvents() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        User student = persistUser("pay-it-" + suffix.toLowerCase() + "@example.com", UserRole.STUDENT);
        Subject math = subjectRepository.findByCode("MATH").orElseThrow();

        Exam paidExam = examRepository.save(Exam.builder()
                .examCode("EX_IT_PAY_" + suffix)
                .title("IT Paid Exam " + suffix)
                .subjectId(math.getId())
                .questionCount(25)
                .durationMinutes(90)
                .difficulty(Difficulty.MEDIUM)
                .pricingType(ExamPricingType.PAID)
                .price(new BigDecimal("50000.00"))
                .status(ExamStatus.PUBLISHED)
                .createdBy(student.getId())
                .version(1)
                .totalAttempts(0)
                .build());

        CreatePaymentOrderRequest orderReq = new CreatePaymentOrderRequest();
        orderReq.setExamId(paidExam.getId());
        PaymentOrderResponse order = paymentService.createOrder(student.getId(), orderReq);
        assertThat(order.getOrderCode()).startsWith("VSAT");

        long txId1 = ThreadLocalRandom.current().nextLong(100_000_000L, 900_000_000L);
        long txId2 = txId1 + 1L;
        String authHeader = "Apikey ci-sepay-webhook-secret";

        // 1st partial transfer: 20,000 VND -> MANUAL_REVIEW (underpayment)
        SepayWebhookPayload part1 = SepayWebhookPayload.builder()
                .id(txId1)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("20000"))
                .referenceCode("IT-REF-1-" + suffix)
                .content(order.getOrderCode())
                .build();
        WebhookProcessResponse resp1 = paymentService.handleSepayWebhook(authHeader, part1, "{\"id\":" + txId1 + "}");
        assertThat(resp1.getStatus()).isEqualTo("MANUAL_REVIEW");
        assertThat(resp1.getReason()).isEqualTo("underpayment");

        // 2nd partial transfer: 30,000 VND -> receivedAmount becomes 50,000 VND
        SepayWebhookPayload part2 = SepayWebhookPayload.builder()
                .id(txId2)
                .transferType("in")
                .accountNumber("0901234567")
                .transferAmount(new BigDecimal("30000"))
                .referenceCode("IT-REF-2-" + suffix)
                .content(order.getOrderCode())
                .build();
        WebhookProcessResponse resp2 = paymentService.handleSepayWebhook(authHeader, part2, "{\"id\":" + txId2 + "}");
        assertThat(resp2.getStatus()).isEqualTo("MANUAL_REVIEW");

        Transaction afterPart2 = transactionRepository.findByTransactionCode(order.getOrderCode()).orElseThrow();
        assertThat(afterPart2.getStatus()).isEqualTo(TransactionStatus.MANUAL_REVIEW);
        assertThat(afterPart2.getReceivedAmount()).isEqualTo(50000L);
        assertThat(paymentWebhookEventRepository.existsByProviderAndProviderTxId("SEPAY", String.valueOf(txId1))).isTrue();
        assertThat(paymentWebhookEventRepository.existsByProviderAndProviderTxId("SEPAY", String.valueOf(txId2))).isTrue();

        // Retry of exact same 2nd partial transfer -> deduplicated by V25 payment_webhook_events (must stay 50,000, not 80,000!)
        WebhookProcessResponse retryResp2 = paymentService.handleSepayWebhook(authHeader, part2, "{\"id\":" + txId2 + "}");
        assertThat(retryResp2.isSuccess()).isTrue();
        assertThat(retryResp2.isProcessed()).isFalse();
        assertThat(retryResp2.getReason()).isEqualTo("already_processed");

        Transaction afterRetry = transactionRepository.findByTransactionCode(order.getOrderCode()).orElseThrow();
        assertThat(afterRetry.getReceivedAmount()).isEqualTo(50000L);
    }

    private User persistUser(String email, UserRole role) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(DUMMY_BCRYPT)
                .fullName("IT User " + role.name())
                .role(role)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());
    }

    private Topic persistTopic(Long subjectId, String code) {
        return topicRepository.save(Topic.builder()
                .subjectId(subjectId)
                .code(code)
                .name("IT Topic " + code)
                .displayOrder(1)
                .isActive(true)
                .build());
    }
}
