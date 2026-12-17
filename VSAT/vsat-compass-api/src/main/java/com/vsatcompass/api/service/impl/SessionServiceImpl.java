package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.SessionRequest;
import com.vsatcompass.api.dto.response.AudioPlayResponse;
import com.vsatcompass.api.dto.response.QuestionAnswerKeyResponse;
import com.vsatcompass.api.dto.response.QuestionGroupResponse;
import com.vsatcompass.api.dto.response.QuestionOptionContentResponse;
import com.vsatcompass.api.dto.response.SessionAnswerKeysResponse;
import com.vsatcompass.api.dto.response.SessionAnswerResponse;
import com.vsatcompass.api.dto.response.SessionQuestionContentResponse;
import com.vsatcompass.api.dto.response.SessionResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.ExamSession;
import com.vsatcompass.api.entity.ExamVariant;
import com.vsatcompass.api.entity.ExamVariantQuestion;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionGroup;
import com.vsatcompass.api.entity.QuestionMatchingChoice;
import com.vsatcompass.api.entity.QuestionMatchingItem;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.QuestionShortAnswerKey;
import com.vsatcompass.api.entity.ScoringProfile;
import com.vsatcompass.api.entity.SessionAnswer;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.entity.enums.ResultReleasePolicy;
import com.vsatcompass.api.entity.enums.SessionMode;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.entity.enums.ShortAnswerValueType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamVariantQuestionRepository;
import com.vsatcompass.api.repository.ExamVariantRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.entity.ExamWindow;
import com.vsatcompass.api.entity.enums.ExamDeliveryMode;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionMatchingItemRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository;
import com.vsatcompass.api.repository.ScoringProfileRepository;
import com.vsatcompass.api.repository.SessionAnswerRepository;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.SessionService;
import com.vsatcompass.api.service.media.MediaStorageService;
import com.vsatcompass.api.util.VsatFormatRules;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements SessionService {

    private final ExamSessionRepository examSessionRepository;
    private final ExamQuestionRepository examQuestionRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final SessionAnswerRepository sessionAnswerRepository;
    private final QuestionGroupRepository questionGroupRepository;
    private final ExamWindowRepository examWindowRepository;

    @Autowired(required = false)
    private QuestionMatchingChoiceRepository questionMatchingChoiceRepository;

    @Autowired(required = false)
    private QuestionMatchingItemRepository questionMatchingItemRepository;

    @Autowired(required = false)
    private QuestionShortAnswerKeyRepository questionShortAnswerKeyRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired(required = false)
    private ScoringProfileRepository scoringProfileRepository;

    @Autowired(required = false)
    private ExamVariantRepository examVariantRepository;

    @Autowired(required = false)
    private ExamVariantQuestionRepository examVariantQuestionRepository;

    @Autowired(required = false)
    private EntitlementService entitlementService;

    @Autowired(required = false)
    private MediaStorageService mediaStorageService;

    @Autowired(required = false)
    private CacheManager cacheManager;

    private static final long ANSWER_DEADLINE_GRACE_SECONDS = 60L;
    private static final long SUBMIT_DEADLINE_GRACE_SECONDS = 120L;
    private static final long OFFLINE_SYNC_GRACE_HOURS = 24L;
    private static final Set<String> ALLOWED_DEVICE_TYPES = Set.of("WEB", "ANDROID", "IOS", "DESKTOP");

    @Override
    @Transactional
    public SessionResponse.SessionInfo startSession(Long userId, SessionRequest.StartSession request) {
        // Resolve session mode (default MOCK_EXAM; accept SCHEDULED_MOCK alias from proctored web lobby)
        SessionMode mode = SessionMode.MOCK_EXAM;
        if (request.getMode() != null) {
            String requestedMode = request.getMode().trim();
            if ("SCHEDULED_MOCK".equalsIgnoreCase(requestedMode)) {
                mode = SessionMode.MOCK_EXAM;
            } else {
                try {
                    mode = SessionMode.valueOf(requestedMode);
                } catch (IllegalArgumentException e) {
                    throw AppException.badRequest("Mode không hợp lệ. Chọn: MOCK_EXAM, PRACTICE");
                }
            }
        }

        Exam exam = null;
        if (examRepository != null) {
            exam = examRepository.findById(request.getExamId())
                    .orElseThrow(() -> AppException.notFound("Exam", request.getExamId()));
            if (exam.getStatus() != null && exam.getStatus() != ExamStatus.PUBLISHED) {
                throw AppException.forbidden("Đề thi chưa được phát hành");
            }
            if (exam.getPricingType() != null && exam.getPricingType() != ExamPricingType.FREE) {
                if (entitlementService == null || !entitlementService.hasExamAccess(userId, exam)) {
                    throw AppException.forbidden("Đề thi yêu cầu mua quyền truy cập");
                }
            }
        }

        // Default totalQuestions to 0 if not provided (client will update via client-submit)
        int totalQuestions = request.getTotalQuestions() != null ? request.getTotalQuestions() : 0;

        Long examWindowId = request.getExamWindowId();
        ExamWindow window = null;
        if (examWindowId != null) {
            window = examWindowRepository.findById(examWindowId)
                    .orElseThrow(() -> AppException.notFound("ExamWindow", examWindowId));
            if (!Objects.equals(window.getExamId(), request.getExamId())) {
                throw AppException.badRequest("Ca thi khong thuoc ve de thi nay");
            }
            if (window.getMode() == ExamDeliveryMode.SCHEDULED_MOCK) {
                OffsetDateTime now = OffsetDateTime.now();
                if (window.getStartAt() != null && now.isBefore(window.getStartAt())) {
                    throw AppException.badRequest("Ca thi chua bat dau");
                }
                OffsetDateTime hardEnd = window.getEndAt() != null
                        ? window.getEndAt().plusMinutes(window.getGracePeriodMinutes() != null ? window.getGracePeriodMinutes() : 0)
                        : null;
                if (hardEnd != null && now.isAfter(hardEnd)) {
                    throw AppException.badRequest("Ca thi da ket thuc");
                }
            }
            if (window.getMaxAttempts() != null && window.getMaxAttempts() > 0) {
                examSessionRepository.acquireUserWindowStartLock(userId, examWindowId);
                long userAttempts = examSessionRepository.countByUserIdAndExamWindowId(userId, examWindowId);
                if (userAttempts >= window.getMaxAttempts()) {
                    throw AppException.badRequest("Ban da vuot qua so lan thi cho phep (" + window.getMaxAttempts() + " lan)");
                }
            }
        } else if (examWindowRepository != null) {
            List<ExamWindow> windows = examWindowRepository.findByExamIdOrderByCreatedAtDesc(request.getExamId());
            if (windows != null && !windows.isEmpty()
                    && windows.stream().allMatch(w -> w.getMode() == ExamDeliveryMode.SCHEDULED_MOCK)) {
                throw AppException.badRequest("Đề thi này chỉ mở theo ca thi tập trung (bắt buộc chọn examWindowId)");
            }
        }

        if (exam != null && exam.getPricingType() != null && exam.getPricingType() != ExamPricingType.FREE) {
            if (entitlementService == null) {
                throw AppException.forbidden("Đề thi yêu cầu mua quyền truy cập");
            }
            entitlementService.consumeExamAccessIfPaid(userId, exam);
        }

        OffsetDateTime startedAt = OffsetDateTime.now();
        OffsetDateTime deadlineAt = computeSessionDeadline(startedAt, exam, window);

        Long assignedVariantId = assignVariantForExam(userId, request.getExamId());

        ExamSession session = ExamSession.builder()
                .userId(userId)
                .examId(request.getExamId())
                .examWindowId(examWindowId)
                .variantId(assignedVariantId)
                .mode(mode)
                .status(SessionStatus.IN_PROGRESS)
                .startedAt(startedAt)
                .deadlineAt(deadlineAt)
                .totalQuestions(totalQuestions)
                .deviceType(normalizeDeviceType(request.getDeviceType()))
                .build();

        session = examSessionRepository.save(session);

        log.info("Session {} started by user {} for exam {} (mode={}, variantId={}, deadlineAt={})",
                session.getId(), userId, request.getExamId(), mode, assignedVariantId, deadlineAt);

        return toSessionInfo(session, orderedQuestionIdsForSession(session));
    }

    @Override
    @Transactional(readOnly = true)
    public SessionResponse.SessionInfo getSessionResult(Long sessionId, Long userId) {
        ExamSession session = loadOwnedSession(sessionId, userId);
        return toSessionInfo(session, orderedQuestionIdsForSession(session));
    }

    @Override
    @Transactional(readOnly = true)
    public SessionQuestionContentResponse getQuestionForSession(
            Long sessionId,
            Long questionId,
            Long currentUserId
    ) {
        ExamSession session = loadOwnedSession(sessionId, currentUserId);
        if (session.getStatus() != SessionStatus.IN_PROGRESS
                && session.getStatus() != SessionStatus.SUBMITTED
                && session.getStatus() != SessionStatus.TIMED_OUT) {
            throw AppException.badRequest(
                    "Session must be IN_PROGRESS, SUBMITTED, or TIMED_OUT (current: " + session.getStatus() + ")");
        }

        ExamQuestion examQuestion = findExamQuestion(session.getExamId(), questionId);
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> AppException.notFound("Question", questionId));
        List<QuestionOptionContentResponse> options = questionOptionRepository
                .findByQuestionIdOrderByDisplayOrderAscIdAsc(questionId)
                .stream()
                .map(opt -> toOptionContent(opt, question.getQuestionType()))
                .toList();

        List<SessionQuestionContentResponse.MatchingChoiceDto> matchingChoices = null;
        if (question.getQuestionType() == QuestionType.MATCHING && questionMatchingChoiceRepository != null) {
            List<QuestionMatchingChoice> foundChoices = questionMatchingChoiceRepository
                    .findByQuestionIdOrderByDisplayOrderAsc(questionId);
            if (foundChoices != null && !foundChoices.isEmpty()) {
                matchingChoices = foundChoices.stream()
                        .map(choice -> SessionQuestionContentResponse.MatchingChoiceDto.builder()
                                .key(choice.getChoiceKey())
                                .text(choice.getChoiceText())
                                .build())
                        .toList();
            }
        }

        boolean allowProtectedAudioPreview = false;
        if (session.getStatus() == SessionStatus.SUBMITTED || session.getStatus() == SessionStatus.TIMED_OUT) {
            allowProtectedAudioPreview = evaluateResultAccess(session).answersReleased();
        }
        final boolean finalAllowProtectedAudioPreview = allowProtectedAudioPreview;

        QuestionGroupResponse group = null;
        if (question.getQuestionGroupId() != null) {
            group = questionGroupRepository.findById(question.getQuestionGroupId())
                    .map(g -> toQuestionGroupResponse(g, finalAllowProtectedAudioPreview))
                    .orElse(null);
        }

        Integer effectiveOrder = examQuestion.getQuestionOrder();
        if (session.getVariantId() != null && examVariantQuestionRepository != null) {
            ExamVariantQuestion vq = examVariantQuestionRepository
                    .findByVariantIdAndExamQuestionId(session.getVariantId(), examQuestion.getId())
                    .orElse(null);
            if (vq != null) {
                if (vq.getQuestionOrder() != null) {
                    effectiveOrder = vq.getQuestionOrder();
                }
                if (question.getQuestionType() == QuestionType.SINGLE_CHOICE
                        && vq.getOptionOrder() != null && !vq.getOptionOrder().isEmpty()) {
                    options = reorderMcqOptions(options, vq.getOptionOrder());
                }
                if (question.getQuestionType() == QuestionType.MATCHING
                        && matchingChoices != null
                        && vq.getSubitemOrder() != null && !vq.getSubitemOrder().isEmpty()) {
                    matchingChoices = reorderMatchingChoices(matchingChoices, vq.getSubitemOrder());
                }
            }
        }

        return SessionQuestionContentResponse.builder()
                .id(question.getId())
                .questionCode(question.getQuestionCode())
                .questionGroupId(question.getQuestionGroupId())
                .questionGroup(group)
                .content(question.getQuestionText())
                .imageUrl(question.getImageUrl())
                .questionType(question.getQuestionType())
                .difficulty(question.getDifficulty())
                .order(effectiveOrder)
                .options(options)
                .matchingChoices(matchingChoices)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public SessionAnswerKeysResponse getAnswerKeysForSession(
            Long sessionId,
            Long currentUserId
    ) {
        ExamSession session = loadOwnedSession(sessionId, currentUserId);
        if (session.getStatus() != SessionStatus.SUBMITTED && session.getStatus() != SessionStatus.TIMED_OUT) {
            throw AppException.badRequest(
                    "Session must be SUBMITTED or TIMED_OUT (current: " + session.getStatus() + ")");
        }

        ResultAccess access = evaluateResultAccess(session);
        if (!access.answersReleased()) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "RESULT_NOT_RELEASED",
                    "Đáp án chưa được công bố theo chính sách của ca thi (" + access.policy() + ")"
            );
        }

        List<ExamQuestion> examQuestions = examQuestionRepository
                .findByExamIdOrderByQuestionOrderAscIdAsc(session.getExamId());
        if (examQuestions == null || examQuestions.isEmpty()) {
            return SessionAnswerKeysResponse.builder()
                    .sessionId(session.getId())
                    .examId(session.getExamId())
                    .questions(List.of())
                    .build();
        }

        List<Long> questionIds = examQuestions.stream()
                .map(ExamQuestion::getQuestionId)
                .distinct()
                .toList();
        Map<Long, Question> questionMap = new HashMap<>();
        Iterable<Question> fetchedQuestions = questionRepository.findAllById(questionIds);
        if (fetchedQuestions != null) {
            for (Question q : fetchedQuestions) {
                if (q != null && q.getId() != null) {
                    questionMap.put(q.getId(), q);
                }
            }
        }

        Map<Long, List<QuestionOption>> optionsByQuestionId = new HashMap<>();
        List<QuestionOption> fetchedOptions = questionOptionRepository
                .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(questionIds);
        if (fetchedOptions != null) {
            for (QuestionOption opt : fetchedOptions) {
                if (opt != null && opt.getQuestionId() != null) {
                    optionsByQuestionId.computeIfAbsent(opt.getQuestionId(), k -> new ArrayList<>()).add(opt);
                }
            }
        }

        Map<Long, QuestionShortAnswerKey> shortAnswerKeyMap = new HashMap<>();
        if (questionShortAnswerKeyRepository != null) {
            List<Long> saIds = questionMap.values().stream()
                    .filter(q -> q.getQuestionType() == QuestionType.SHORT_ANSWER)
                    .map(Question::getId)
                    .toList();
            if (!saIds.isEmpty()) {
                Iterable<QuestionShortAnswerKey> fetchedKeys = questionShortAnswerKeyRepository.findAllById(saIds);
                if (fetchedKeys != null) {
                    for (QuestionShortAnswerKey key : fetchedKeys) {
                        if (key != null && key.getQuestionId() != null) {
                            shortAnswerKeyMap.put(key.getQuestionId(), key);
                        }
                    }
                }
            }
        }

        List<QuestionAnswerKeyResponse> questions = examQuestions.stream()
                .map(eq -> toAnswerKey(eq, questionMap, optionsByQuestionId, shortAnswerKeyMap))
                .toList();

        return SessionAnswerKeysResponse.builder()
                .sessionId(session.getId())
                .examId(session.getExamId())
                .questions(questions)
                .build();
    }

    @Override
    @Transactional
    public SessionResponse.ViolationResult recordViolation(
            Long userId,
            Long sessionId,
            SessionRequest.RecordViolation request
    ) {
        ExamSession session = loadOwnedSessionForUpdate(sessionId, userId);

        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            return SessionResponse.ViolationResult.builder()
                    .sessionId(sessionId)
                    .violationCount(session.getViolationCount() != null ? session.getViolationCount() : 0)
                    .maxViolations(3)
                    .autoSubmitted(false)
                    .sessionStatus(session.getStatus().name())
                    .score(visibleScore(session))
                    .build();
        }

        int newCount = (session.getViolationCount() != null ? session.getViolationCount() : 0) + 1;
        session.setViolationCount(newCount);

        Map<String, Object> logEntry = new HashMap<>();
        logEntry.put("violationType", request.getViolationType());
        if (request.getDetails() != null) {
            logEntry.put("details", request.getDetails());
        }
        logEntry.put("timestamp", request.getTimestamp() != null ? request.getTimestamp() : OffsetDateTime.now().toString());
        logEntry.put("recordedAt", OffsetDateTime.now().toString());

        List<Map<String, Object>> logs = session.getProctoringLogs();
        if (logs == null) {
            logs = new ArrayList<>();
        } else {
            logs = new ArrayList<>(logs);
        }
        logs.add(logEntry);
        session.setProctoringLogs(logs);

        session = examSessionRepository.save(session);

        log.warn("Proctoring violation recorded: session={} user={} type={} count={}",
                sessionId, userId, request.getViolationType(), newCount);

        if (newCount >= 3 && session.getStatus() == SessionStatus.IN_PROGRESS) {
            log.warn("Session {} reached violation limit ({} >= 3). Auto-submitting...", sessionId, newCount);
            SessionResponse.SessionInfo submitted = finalizeSessionServerSide(
                    session, SessionStatus.SUBMITTED, OffsetDateTime.now(), false);
            evictLeaderboardCache();
            return SessionResponse.ViolationResult.builder()
                    .sessionId(sessionId)
                    .violationCount(newCount)
                    .maxViolations(3)
                    .autoSubmitted(true)
                    .sessionStatus(submitted.getStatus())
                    .score(submitted.getScore())
                    .build();
        }

        return SessionResponse.ViolationResult.builder()
                .sessionId(sessionId)
                .violationCount(newCount)
                .maxViolations(3)
                .autoSubmitted(false)
                .sessionStatus(session.getStatus().name())
                .score(visibleScore(session))
                .build();
    }

    @Override
    @Transactional
    public void submitAnswer(Long userId, Long sessionId, SessionRequest.SubmitAnswer request) {
        ExamSession session = loadOwnedSessionForUpdate(sessionId, userId);
        if (session.getStatus() == SessionStatus.SUBMITTED) {
            throw AppException.sessionAlreadySubmitted();
        }
        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            throw AppException.badRequest("Phiên thi không ở trạng thái IN_PROGRESS (hiện tại: " + session.getStatus() + ")");
        }
        if (session.getDeadlineAt() != null
                && OffsetDateTime.now().isAfter(session.getDeadlineAt().plusSeconds(ANSWER_DEADLINE_GRACE_SECONDS))) {
            throw AppException.invalidState("Đã hết thời gian làm bài, không thể cập nhật đáp án");
        }

        Long questionId = request.getQuestionId();
        if (questionId == null) {
            throw AppException.badRequest("questionId và câu trả lời không được để trống");
        }

        // Confirm the question belongs to the session's exam
        ExamQuestion examQuestion = findExamQuestion(session.getExamId(), questionId);

        Long selectedOptionId = request.getSelectedOptionId();
        Map<String, Object> payload = request.getAnswerPayload();

        if (selectedOptionId == null && (payload == null || payload.isEmpty())) {
            // ponytail: deleting row also clears bookmark if any
            sessionAnswerRepository.findBySessionIdAndQuestionId(sessionId, questionId)
                    .ifPresent(existing -> {
                        sessionAnswerRepository.delete(existing);
                        session.setAnsweredCount((int) sessionAnswerRepository.countBySessionId(sessionId));
                        examSessionRepository.save(session);
                    });
            return;
        }

        Question question = questionRepository.findById(questionId).orElse(null);
        List<QuestionOption> options = questionOptionRepository
                .findByQuestionIdOrderByDisplayOrderAscIdAsc(questionId);
        ResolvedScoringRules scoringRules = resolveScoringRules(session.getExamId());

        AnswerEvaluation evaluation = evaluateAnswer(
                sessionId, questionId, question, options, selectedOptionId, payload, true, scoringRules);

        OffsetDateTime answeredAt = OffsetDateTime.now();

        // Idempotent: if an answer for (session, question) already exists, update it in-place
        SessionAnswer row = sessionAnswerRepository
                .findBySessionIdAndQuestionId(sessionId, questionId)
                .orElseGet(() -> SessionAnswer.builder()
                        .sessionId(sessionId)
                        .questionId(questionId)
                        .questionOrder(examQuestion.getQuestionOrder())
                        .build());
        row.setQuestionOrder(examQuestion.getQuestionOrder());
        row.setSelectedOptionId(evaluation.effectiveOptionId());
        row.setAnswerPayload(payload);
        row.setIsCorrect(evaluation.isCorrect());
        row.setCorrectSubitems(evaluation.correctSubitems());
        row.setTotalSubitems(evaluation.totalSubitems());
        row.setRawPointsAwarded(evaluation.rawPointsAwarded());
        row.setIsBookmarked(Boolean.TRUE.equals(request.getBookmarked()));
        row.setTimeSpentSeconds(request.getTimeSpentSeconds() != null ? request.getTimeSpentSeconds() : 0);
        row.setAnsweredAt(answeredAt);
        sessionAnswerRepository.save(row);

        // Keep session.answeredCount fresh so clients can show a live progress bar.
        long answeredCount = sessionAnswerRepository.countBySessionId(sessionId);
        session.setAnsweredCount((int) answeredCount);
        examSessionRepository.save(session);

        log.debug("Session {} answer saved: question={}", sessionId, questionId);
    }

    @Override
    @Transactional
    @CacheEvict(value = "leaderboard", allEntries = true)
    public SessionResponse.SessionInfo serverSubmit(Long userId, Long sessionId) {
        ExamSession session = loadOwnedSessionForUpdate(sessionId, userId);
        if (session.getStatus() == SessionStatus.SUBMITTED) {
            throw AppException.sessionAlreadySubmitted();
        }
        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            throw AppException.badRequest("Phiên thi không ở trạng thái IN_PROGRESS (hiện tại: " + session.getStatus() + ")");
        }

        boolean allowOffline = isOfflineAllowed(session);
        OffsetDateTime now = OffsetDateTime.now();
        if (!allowOffline && session.getDeadlineAt() != null
                && now.isAfter(session.getDeadlineAt().plusSeconds(SUBMIT_DEADLINE_GRACE_SECONDS))) {
            throw AppException.invalidState("Phiên thi đã quá thời hạn nộp bài");
        }

        return finalizeSessionServerSide(session, SessionStatus.SUBMITTED, now, false);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean finalizeTimedOutSession(Long sessionId) {
        Optional<ExamSession> sessionOpt = examSessionRepository.findByIdForUpdate(sessionId);
        if (sessionOpt == null || sessionOpt.isEmpty()) {
            return false;
        }
        ExamSession session = sessionOpt.get();
        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            return false;
        }
        OffsetDateTime now = OffsetDateTime.now();
        if (session.getDeadlineAt() == null) {
            return false;
        }
        ExamWindow offlineWindow = null;
        if (session.getExamWindowId() != null && examWindowRepository != null) {
            offlineWindow = examWindowRepository.findById(session.getExamWindowId()).orElse(null);
        }
        boolean allowOffline = offlineWindow != null && Boolean.TRUE.equals(offlineWindow.getAllowOffline());
        if (allowOffline) {
            OffsetDateTime offlineBase = offlineWindow.getEndAt() != null
                    ? offlineWindow.getEndAt()
                    : session.getDeadlineAt();
            if (!now.isAfter(offlineBase.plusHours(OFFLINE_SYNC_GRACE_HOURS))) {
                return false;
            }
        } else if (!now.isAfter(session.getDeadlineAt().plusSeconds(SUBMIT_DEADLINE_GRACE_SECONDS))) {
            return false;
        }

        finalizeSessionServerSide(session, SessionStatus.TIMED_OUT, now, true);
        evictLeaderboardCache();
        return true;
    }

    private SessionResponse.SessionInfo finalizeSessionServerSide(
            ExamSession session,
            SessionStatus targetStatus,
            OffsetDateTime now,
            boolean allowEmptyExam
    ) {
        Long sessionId = session.getId();
        List<SessionAnswer> rows = sessionAnswerRepository.findBySessionId(sessionId);

        List<ExamQuestion> examQuestions = examQuestionRepository
                .findByExamIdOrderByQuestionOrderAscIdAsc(session.getExamId());
        int totalQuestions = examQuestions != null ? examQuestions.size() : 0;
        if (totalQuestions <= 0 && !allowEmptyExam) {
            throw AppException.badRequest("Đề thi không có câu hỏi nào, không thể nộp bài");
        }

        int correctCount = (int) rows.stream()
                .filter(r -> Boolean.TRUE.equals(r.getIsCorrect()))
                .count();
        int answeredCount = rows.size();
        int wrongCount = Math.max(0, answeredCount - correctCount);
        int skippedCount = Math.max(0, totalQuestions - answeredCount);

        BigDecimal rawScore = rows.stream()
                .map(r -> r.getRawPointsAwarded() != null
                        ? r.getRawPointsAwarded()
                        : (Boolean.TRUE.equals(r.getIsCorrect()) ? BigDecimal.valueOf(6.0) : BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal maxRawScore = (examQuestions != null ? examQuestions : List.<ExamQuestion>of()).stream()
                .map(eq -> eq.getMaxRawScore() != null ? eq.getMaxRawScore() : VsatFormatRules.DEFAULT_QUESTION_SCORE)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal scorePercentage;
        if (maxRawScore.compareTo(BigDecimal.ZERO) > 0) {
            scorePercentage = rawScore.multiply(BigDecimal.valueOf(100.0))
                    .divide(maxRawScore, 2, RoundingMode.HALF_UP);
        } else {
            scorePercentage = BigDecimal.ZERO;
        }

        Integer timeSpentSeconds = session.getTimeSpentSeconds();
        if (timeSpentSeconds == null) {
            timeSpentSeconds = resolveSubmittedTimeSpent(session, null, false, now);
        }

        ResolvedScoringRules scoringRules = resolveScoringRules(session.getExamId());

        session.setStatus(targetStatus);
        session.setSubmittedAt(now);
        session.setTotalQuestions(totalQuestions);
        session.setAnsweredCount(answeredCount);
        session.setCorrectCount(correctCount);
        session.setWrongCount(wrongCount);
        session.setSkippedCount(skippedCount);
        session.setScore(scorePercentage);
        session.setScorePercentage(scorePercentage);
        session.setRawScore(rawScore);
        session.setMaxRawScore(maxRawScore);
        if (scoringRules.profileCode() != null) {
            session.setScoringProfileCode(scoringRules.profileCode());
        }
        session.setTimeSpentSeconds(timeSpentSeconds != null ? timeSpentSeconds : 0);

        session = examSessionRepository.save(session);

        log.info("Session {} finalized as {} for user {}: {}/{} correct ({}%, raw {}/{})",
                session.getId(), targetStatus, session.getUserId(), correctCount, totalQuestions,
                scorePercentage, rawScore, maxRawScore);

        return toSessionInfo(session, orderedQuestionIdsForSession(session));
    }

    @Override
    @Transactional
    @CacheEvict(value = "leaderboard", allEntries = true)
    public SessionResponse.SessionInfo clientSubmit(Long userId, Long sessionId, SessionRequest.ClientSubmit request) {
        ExamSession session = loadOwnedSessionForUpdate(sessionId, userId);

        if (session.getStatus() == SessionStatus.SUBMITTED) {
            throw AppException.sessionAlreadySubmitted();
        }
        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            throw AppException.badRequest("Phiên thi không ở trạng thái IN_PROGRESS (hiện tại: " + session.getStatus() + ")");
        }

        ExamWindow offlineWindow = (session.getExamWindowId() != null && examWindowRepository != null)
                ? examWindowRepository.findById(session.getExamWindowId()).orElse(null)
                : null;
        boolean allowOffline = offlineWindow != null && Boolean.TRUE.equals(offlineWindow.getAllowOffline());
        OffsetDateTime now = OffsetDateTime.now();
        if (!allowOffline && session.getDeadlineAt() != null
                && now.isAfter(session.getDeadlineAt().plusSeconds(SUBMIT_DEADLINE_GRACE_SECONDS))) {
            throw AppException.invalidState("Phiên thi đã quá thời hạn nộp bài");
        }
        if (allowOffline) {
            OffsetDateTime offlineBase = offlineWindow.getEndAt() != null
                    ? offlineWindow.getEndAt()
                    : session.getDeadlineAt();
            if (offlineBase != null && now.isAfter(offlineBase.plusHours(OFFLINE_SYNC_GRACE_HOURS))) {
                throw AppException.invalidState("Đã quá hạn đồng bộ bài thi offline");
            }
        }

        List<ExamQuestion> examQuestions = examQuestionRepository
                .findByExamIdOrderByQuestionOrderAscIdAsc(session.getExamId());
        if (examQuestions == null || examQuestions.isEmpty()) {
            throw AppException.badRequest("Đề thi không có câu hỏi nào, không thể nộp bài");
        }

        int totalQuestions = examQuestions.size();
        BigDecimal maxRawScore = examQuestions.stream()
                .map(eq -> eq.getMaxRawScore() != null ? eq.getMaxRawScore() : VsatFormatRules.DEFAULT_QUESTION_SCORE)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        ResolvedScoringRules scoringRules = resolveScoringRules(session.getExamId());
        ClientScoreSummary summary = scoreAndPersistClientAnswers(session, examQuestions, request.getAnswers(), scoringRules);

        int answeredCount = summary.answeredCount();
        int correctCount = summary.correctCount();
        int wrongCount = Math.max(0, answeredCount - correctCount);
        int skippedCount = Math.max(0, totalQuestions - answeredCount);
        BigDecimal rawScore = summary.rawScore();

        BigDecimal scorePercentage = maxRawScore.compareTo(BigDecimal.ZERO) > 0
                ? rawScore.multiply(BigDecimal.valueOf(100.0)).divide(maxRawScore, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        int timeSpentSeconds = resolveSubmittedTimeSpent(session, request.getTimeSpentSeconds(), allowOffline, now);

        session.setStatus(SessionStatus.SUBMITTED);
        session.setSubmittedAt(now);
        session.setScore(scorePercentage);
        session.setScorePercentage(scorePercentage);
        session.setRawScore(rawScore);
        session.setMaxRawScore(maxRawScore);
        if (scoringRules.profileCode() != null) {
            session.setScoringProfileCode(scoringRules.profileCode());
        }
        session.setCorrectCount(correctCount);
        session.setTotalQuestions(totalQuestions);
        session.setAnsweredCount(answeredCount);
        session.setWrongCount(wrongCount);
        session.setSkippedCount(skippedCount);
        session.setTimeSpentSeconds(timeSpentSeconds);

        session = examSessionRepository.save(session);

        log.info("Session {} client-submitted & server-scored for user {}: {}/{} correct ({}%, raw {}/{})",
                session.getId(), userId, correctCount, totalQuestions, scorePercentage, rawScore, maxRawScore);

        return toSessionInfo(session, orderedQuestionIdsForSession(session));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SessionAnswerResponse> getSessionAnswers(Long sessionId, Long userId) {
        ExamSession session = loadOwnedSession(sessionId, userId);
        if (session.getStatus() != SessionStatus.IN_PROGRESS
                && session.getStatus() != SessionStatus.SUBMITTED
                && session.getStatus() != SessionStatus.TIMED_OUT) {
            throw AppException.badRequest(
                    "Session must be IN_PROGRESS, SUBMITTED, or TIMED_OUT (current: " + session.getStatus() + ")");
        }

        List<SessionAnswer> answers = sessionAnswerRepository.findBySessionId(sessionId);
        return answers.stream()
                .map(a -> SessionAnswerResponse.builder()
                        .questionId(a.getQuestionId())
                        .questionOrder(a.getQuestionOrder())
                        .selectedOptionId(a.getSelectedOptionId())
                        .answerPayload(a.getAnswerPayload())
                        .bookmarked(a.getIsBookmarked())
                        .timeSpentSeconds(a.getTimeSpentSeconds())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Integer> getAudioPlayCounts(Long sessionId, Long userId) {
        ExamSession session = loadOwnedSession(sessionId, userId);
        if (session.getStatus() != SessionStatus.IN_PROGRESS
                && session.getStatus() != SessionStatus.SUBMITTED
                && session.getStatus() != SessionStatus.TIMED_OUT) {
            throw AppException.badRequest(
                    "Session must be IN_PROGRESS, SUBMITTED, or TIMED_OUT (current: " + session.getStatus() + ")");
        }
        Map<String, Integer> counts = session.getAudioPlayCounts();
        return counts != null ? counts : Map.of();
    }

    @Override
    @Transactional
    public AudioPlayResponse recordAudioPlay(Long sessionId, Long userId, SessionRequest.RecordAudioPlay request) {
        Optional<ExamSession> sessionOpt = examSessionRepository.findByIdForUpdate(sessionId);
        if (sessionOpt == null || sessionOpt.isEmpty()) {
            sessionOpt = examSessionRepository.findById(sessionId);
        }
        ExamSession session = (sessionOpt != null ? sessionOpt : Optional.<ExamSession>empty())
                .orElseThrow(() -> AppException.notFound("ExamSession", sessionId));

        if (!session.getUserId().equals(userId)) {
            throw AppException.sessionForbidden();
        }
        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            throw AppException.badRequest("Phiên thi không ở trạng thái IN_PROGRESS (hiện tại: " + session.getStatus() + ")");
        }
        if (session.getDeadlineAt() != null
                && OffsetDateTime.now().isAfter(session.getDeadlineAt().plusSeconds(ANSWER_DEADLINE_GRACE_SECONDS))) {
            throw AppException.invalidState("Đã hết thời gian làm bài, không thể phát audio");
        }

        String audioKey = request != null ? request.getAudioKey() : null;
        if (audioKey == null || !audioKey.matches("^[gq]:\\d+$")) {
            throw AppException.badRequest("audioKey phải có định dạng g:{id} hoặc q:{id}");
        }

        String prefix = audioKey.substring(0, 1);
        long targetId;
        try {
            targetId = Long.parseLong(audioKey.substring(2));
        } catch (NumberFormatException e) {
            throw AppException.badRequest("audioKey không hợp lệ");
        }

        int maxPlays = 2;
        QuestionGroup resolvedGroup = null;

        if ("g".equals(prefix)) {
            boolean groupInExam = examQuestionRepository.existsByExamIdAndQuestionGroupId(
                    session.getExamId(), targetId);
            if (!groupInExam) {
                throw new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Nhóm câu hỏi nghe không thuộc đề thi này");
            }

            resolvedGroup = questionGroupRepository.findById(targetId).orElse(null);
            if (resolvedGroup != null && resolvedGroup.getMaxPlays() != null && resolvedGroup.getMaxPlays() > 0) {
                maxPlays = resolvedGroup.getMaxPlays();
            }
        } else {
            boolean questionInExam = examQuestionRepository.existsByExamIdAndQuestionId(
                    session.getExamId(), targetId);
            if (!questionInExam) {
                throw new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Câu hỏi nghe không thuộc đề thi này");
            }

            Question q = questionRepository.findById(targetId).orElse(null);
            if (q != null && q.getQuestionGroupId() != null) {
                resolvedGroup = questionGroupRepository.findById(q.getQuestionGroupId()).orElse(null);
                if (resolvedGroup != null && resolvedGroup.getMaxPlays() != null && resolvedGroup.getMaxPlays() > 0) {
                    maxPlays = resolvedGroup.getMaxPlays();
                }
            }
        }

        String canonicalKey = resolvedGroup != null
                ? ("g:" + resolvedGroup.getId())
                : audioKey;

        Map<String, Integer> counts = session.getAudioPlayCounts();
        if (counts == null) {
            counts = new HashMap<>();
        } else {
            counts = new HashMap<>(counts);
        }

        int current = counts.getOrDefault(canonicalKey, 0);
        if (current >= maxPlays) {
            throw AppException.conflict("Đã hết số lượt nghe tối đa (" + maxPlays + " lượt) cho phần nghe này");
        }

        int updated = current + 1;
        counts.put(canonicalKey, updated);
        session.setAudioPlayCounts(counts);
        examSessionRepository.save(session);

        String signedOrPublicAudioUrl = null;
        Long expiresInSeconds = null;
        if (resolvedGroup != null) {
            if (resolvedGroup.getAudioObjectKey() != null && !resolvedGroup.getAudioObjectKey().isBlank()) {
                if (mediaStorageService == null) {
                    throw new IllegalStateException("MediaStorageService chưa được cấu hình để cấp URL phát audio");
                }
                MediaStorageService.PresignedMediaUrl presigned =
                        mediaStorageService.createPresignedGetUrl(resolvedGroup.getAudioObjectKey());
                signedOrPublicAudioUrl = presigned.url();
                expiresInSeconds = presigned.expiresInSeconds();
            } else if (resolvedGroup.getAudioUrl() != null && !resolvedGroup.getAudioUrl().isBlank()) {
                signedOrPublicAudioUrl = resolvedGroup.getAudioUrl();
            }
        }

        return AudioPlayResponse.builder()
                .audioKey(canonicalKey)
                .playCount(updated)
                .maxPlays(maxPlays)
                .allowed(true)
                .audioUrl(signedOrPublicAudioUrl)
                .expiresInSeconds(expiresInSeconds)
                .build();
    }

    private record AnswerEvaluation(
            Long effectiveOptionId,
            Boolean isCorrect,
            Integer correctSubitems,
            Integer totalSubitems,
            BigDecimal rawPointsAwarded
    ) {}

    private record ClientScoreSummary(
            int answeredCount,
            int correctCount,
            BigDecimal rawScore
    ) {}

    private record ResolvedScoringRules(
            String profileCode,
            Map<Integer, Double> tfCorrectPoints,
            double singleChoiceCorrect,
            double matchingPerItem,
            double shortAnswerCorrect
    ) {
        static ResolvedScoringRules defaults() {
            return new ResolvedScoringRules(
                    null,
                    Map.of(0, 0.0, 1, 1.0, 2, 2.0, 3, 3.0, 4, 6.0),
                    6.0,
                    1.5,
                    6.0
            );
        }

        double tfScoreFor(int matched) {
            if (tfCorrectPoints.containsKey(matched)) {
                return tfCorrectPoints.get(matched);
            }
            return matched > 4 ? tfCorrectPoints.getOrDefault(4, 6.0) : 0.0;
        }
    }

    private ResolvedScoringRules resolveScoringRules(Long examId) {
        if (examId == null || examRepository == null || scoringProfileRepository == null) {
            return ResolvedScoringRules.defaults();
        }
        Optional<ScoringProfile> profileOpt = examRepository.findById(examId)
                .map(Exam::getScoringProfileId)
                .flatMap(scoringProfileRepository::findById);
        if (profileOpt.isEmpty()) {
            return ResolvedScoringRules.defaults();
        }
        ScoringProfile profile = profileOpt.get();
        Map<String, Object> rules = profile.getRules();
        if (rules == null || rules.isEmpty()) {
            return new ResolvedScoringRules(
                    profile.getCode(),
                    ResolvedScoringRules.defaults().tfCorrectPoints(),
                    6.0,
                    1.5,
                    6.0
            );
        }

        Map<Integer, Double> tfMap = new HashMap<>(ResolvedScoringRules.defaults().tfCorrectPoints());
        Object tfObj = rules.get("TRUE_FALSE");
        if (tfObj instanceof Map<?, ?> tfSection) {
            Object ccObj = tfSection.get("correctCountPoints");
            if (ccObj instanceof Map<?, ?> ccMap) {
                for (Map.Entry<?, ?> entry : ccMap.entrySet()) {
                    try {
                        int k = Integer.parseInt(String.valueOf(entry.getKey()).trim());
                        if (entry.getValue() instanceof Number n) {
                            tfMap.put(k, n.doubleValue());
                        }
                    } catch (NumberFormatException ignored) {
                        // ignore non-numeric keys
                    }
                }
            }
        }

        double scPts = extractRuleDouble(rules, "SINGLE_CHOICE", "correct", 6.0);
        double matchPerItem = extractRuleDouble(rules, "MATCHING", "perCorrectItem", 1.5);
        double saPts = extractRuleDouble(rules, "SHORT_ANSWER", "correct", 6.0);
        return new ResolvedScoringRules(profile.getCode(), Map.copyOf(tfMap), scPts, matchPerItem, saPts);
    }

    private double extractRuleDouble(Map<String, Object> rules, String sectionKey, String fieldKey, double fallback) {
        Object sectionObj = rules.get(sectionKey);
        if (sectionObj instanceof Map<?, ?> section) {
            Object val = section.get(fieldKey);
            if (val instanceof Number n) {
                return n.doubleValue();
            }
        }
        return fallback;
    }

    private AnswerEvaluation evaluateAnswer(
            Long sessionId,
            Long questionId,
            Question question,
            List<QuestionOption> options,
            Long selectedOptionId,
            Map<String, Object> payload,
            boolean strictOptionValidation,
            ResolvedScoringRules scoringRules
    ) {
        return evaluateAnswer(
                sessionId, questionId, question, options, null, false, null,
                selectedOptionId, payload, strictOptionValidation, scoringRules);
    }

    private AnswerEvaluation evaluateAnswer(
            Long sessionId,
            Long questionId,
            Question question,
            List<QuestionOption> options,
            QuestionShortAnswerKey preloadedShortAnswerKey,
            boolean shortAnswerKeyPreloaded,
            List<QuestionMatchingItem> preloadedMatchingItems,
            Long selectedOptionId,
            Map<String, Object> payload,
            boolean strictOptionValidation,
            ResolvedScoringRules scoringRules
    ) {
        boolean isCorrect = false;
        Integer correctSubitems;
        Integer totalSubitems;
        BigDecimal rawPoints;
        Long effectiveOptionId = selectedOptionId;

        if (payload != null && !payload.isEmpty()) {
            QuestionType qType = question != null ? question.getQuestionType() : QuestionType.SINGLE_CHOICE;
            if (qType == null) qType = QuestionType.SINGLE_CHOICE;

            if (qType != QuestionType.SINGLE_CHOICE && qType != QuestionType.MULTIPLE_CHOICE
                    && effectiveOptionId != null && !strictOptionValidation
                    && resolveOption(options, effectiveOptionId).isEmpty()) {
                log.warn("Client submit unresolvable option for session={} question={} optionId={}",
                        sessionId, questionId, effectiveOptionId);
                effectiveOptionId = null;
            }

            switch (qType) {
                case TRUE_FALSE -> {
                    int matched = 0;
                    int total = options.isEmpty() ? payload.size() : options.size();
                    if (total == 0) total = 4;

                    for (int i = 0; i < options.size(); i++) {
                        QuestionOption opt = options.get(i);
                        String key = opt.getOptionLabel() != null
                                ? opt.getOptionLabel().toLowerCase().trim()
                                : String.valueOf((char) ('a' + i));
                        Object userVal = payload.get(key);
                        if (userVal == null) {
                            userVal = payload.get(key.toUpperCase());
                        }
                        if (userVal != null) {
                            Optional<Boolean> userBoolOpt = parseBooleanValue(userVal);
                            boolean expectedBool = Boolean.TRUE.equals(opt.getIsCorrect());
                            if (userBoolOpt.isPresent() && userBoolOpt.get() == expectedBool) {
                                matched++;
                            }
                        }
                    }
                    correctSubitems = matched;
                    totalSubitems = total;
                    isCorrect = (matched == total && total > 0);
                    rawPoints = BigDecimal.valueOf(scoringRules.tfScoreFor(matched));
                }
                case MATCHING -> {
                    if (options != null && !options.isEmpty()) {
                        int matchedCount = 0;
                        int total = options.size();

                        for (QuestionOption opt : options) {
                            String key = opt.getOptionLabel() != null ? opt.getOptionLabel().trim() : "";
                            Object userVal = payload.get(key);
                            if (userVal != null && opt.getOptionText() != null) {
                                String userStr = String.valueOf(userVal).trim();
                                String expectedTarget = VsatFormatRules.matchTarget(opt.getOptionText());
                                if (!expectedTarget.isEmpty() && expectedTarget.equalsIgnoreCase(userStr)) {
                                    matchedCount++;
                                }
                            }
                        }
                        if (matchedCount > total) {
                            matchedCount = total;
                        }
                        correctSubitems = matchedCount;
                        totalSubitems = total;
                        isCorrect = (matchedCount == total && total > 0);
                        rawPoints = BigDecimal.valueOf(matchedCount * scoringRules.matchingPerItem());
                    } else {
                        List<QuestionMatchingItem> matchingItems = preloadedMatchingItems;
                        if (matchingItems == null && questionMatchingItemRepository != null && questionId != null) {
                            matchingItems = questionMatchingItemRepository.findByQuestionIdOrderByDisplayOrderAsc(questionId);
                        }
                        if (matchingItems == null || matchingItems.isEmpty()) {
                            correctSubitems = 0;
                            totalSubitems = 0;
                            isCorrect = false;
                            rawPoints = BigDecimal.ZERO;
                        } else {
                            int matchedCount = 0;
                            int total = matchingItems.size();
                            for (QuestionMatchingItem item : matchingItems) {
                                String key = item.getItemKey() != null ? item.getItemKey().trim() : "";
                                Object userVal = payload.get(key);
                                if (userVal != null && item.getCorrectChoiceKey() != null) {
                                    String userStr = String.valueOf(userVal).trim();
                                    if (!item.getCorrectChoiceKey().isBlank()
                                            && item.getCorrectChoiceKey().trim().equalsIgnoreCase(userStr)) {
                                        matchedCount++;
                                    }
                                }
                            }
                            correctSubitems = Math.min(matchedCount, total);
                            totalSubitems = total;
                            isCorrect = (correctSubitems == total && total > 0);
                            rawPoints = BigDecimal.valueOf(correctSubitems * scoringRules.matchingPerItem());
                        }
                    }
                }
                case SHORT_ANSWER -> {
                    Object val = payload.get("value");
                    if (val == null) val = payload.get("answer");
                    if (val == null) val = payload.get("text");
                    if (val == null && !payload.isEmpty()) {
                        val = payload.values().iterator().next();
                    }
                    String userStr = val != null ? String.valueOf(val).trim() : "";

                    boolean matches = evaluateShortAnswer(
                            questionId, userStr, options, preloadedShortAnswerKey, shortAnswerKeyPreloaded);
                    correctSubitems = matches ? 1 : 0;
                    totalSubitems = 1;
                    isCorrect = matches;
                    rawPoints = matches ? BigDecimal.valueOf(scoringRules.shortAnswerCorrect()) : BigDecimal.ZERO;
                }
                default -> {
                    Long candidateOptId = effectiveOptionId;
                    if (candidateOptId == null && payload.containsKey("selectedOptionId")) {
                        try {
                            candidateOptId = parseLongValue(payload.get("selectedOptionId"));
                        } catch (NumberFormatException ex) {
                            if (strictOptionValidation) {
                                throw AppException.badRequest("selectedOptionId không hợp lệ cho câu hỏi " + questionId);
                            }
                            log.warn("Client submit unparseable option for session={} question={}", sessionId, questionId);
                            return new AnswerEvaluation(null, false, 0, 1, BigDecimal.ZERO);
                        }
                    }
                    if (candidateOptId != null) {
                        Optional<QuestionOption> chosenOpt = resolveOption(options, candidateOptId);
                        if (chosenOpt.isEmpty()) {
                            if (strictOptionValidation) {
                                throw AppException.badRequest("Option " + candidateOptId + " không thuộc câu hỏi " + questionId);
                            }
                            log.warn("Client submit unresolvable option for session={} question={} optionId={}",
                                    sessionId, questionId, candidateOptId);
                            return new AnswerEvaluation(null, false, 0, 1, BigDecimal.ZERO);
                        }
                        effectiveOptionId = candidateOptId;
                        isCorrect = Boolean.TRUE.equals(chosenOpt.get().getIsCorrect());
                    }
                    correctSubitems = isCorrect ? 1 : 0;
                    totalSubitems = 1;
                    rawPoints = isCorrect ? BigDecimal.valueOf(scoringRules.singleChoiceCorrect()) : BigDecimal.ZERO;
                }
            }
        } else {
            Optional<QuestionOption> chosenOpt = resolveOption(options, effectiveOptionId);
            if (chosenOpt.isEmpty()) {
                if (strictOptionValidation) {
                    throw AppException.badRequest("Option " + effectiveOptionId + " không thuộc câu hỏi " + questionId);
                }
                log.warn("Client submit unresolvable option for session={} question={} optionId={}",
                        sessionId, questionId, effectiveOptionId);
                return new AnswerEvaluation(null, false, 0, 1, BigDecimal.ZERO);
            }

            isCorrect = Boolean.TRUE.equals(chosenOpt.get().getIsCorrect());
            correctSubitems = isCorrect ? 1 : 0;
            totalSubitems = 1;
            rawPoints = isCorrect ? BigDecimal.valueOf(scoringRules.singleChoiceCorrect()) : BigDecimal.ZERO;
        }

        return new AnswerEvaluation(effectiveOptionId, isCorrect, correctSubitems, totalSubitems, rawPoints);
    }

    private boolean evaluateShortAnswer(
            Long questionId,
            String userStr,
            List<QuestionOption> options,
            QuestionShortAnswerKey preloadedKey,
            boolean keyPreloaded
    ) {
        QuestionShortAnswerKey key = preloadedKey;
        if (!keyPreloaded && key == null && questionShortAnswerKeyRepository != null && questionId != null) {
            key = questionShortAnswerKeyRepository.findById(questionId).orElse(null);
        }
        if (key != null) {
            String candidate = key.isTrimWhitespace() ? (userStr == null ? "" : userStr.trim()) : (userStr == null ? "" : userStr);
            if (key.getValueType() == ShortAnswerValueType.NUMERIC && key.getNumericValue() != null) {
                try {
                    BigDecimal userNum = new BigDecimal(candidate.replace(',', '.'));
                    BigDecimal tol = key.getNumericTolerance() != null
                            ? key.getNumericTolerance()
                            : new BigDecimal("0.0001");
                    return userNum.subtract(key.getNumericValue()).abs().compareTo(tol) <= 0;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
            List<String> accepted = key.getAcceptedAnswers();
            if (accepted != null && !accepted.isEmpty()) {
                for (String ans : accepted) {
                    if (ans == null) continue;
                    String target = key.isTrimWhitespace() ? ans.trim() : ans;
                    if (key.isCaseSensitive() ? candidate.equals(target) : candidate.equalsIgnoreCase(target)) {
                        return true;
                    }
                }
                return false;
            }
        }
        String expected = "";
        for (QuestionOption opt : options) {
            if (Boolean.TRUE.equals(opt.getIsCorrect()) || options.size() == 1) {
                expected = opt.getOptionText() != null ? opt.getOptionText().trim() : "";
                break;
            }
        }
        return isShortAnswerEqual(userStr, expected);
    }

    private Optional<QuestionOption> resolveOption(List<QuestionOption> options, Long optionId) {
        if (optionId == null || options == null) return Optional.empty();
        return options.stream()
                .filter(option -> Objects.equals(option.getId(), optionId))
                .findFirst();
    }

    private ClientScoreSummary scoreAndPersistClientAnswers(
            ExamSession session,
            List<ExamQuestion> examQuestions,
            List<SessionRequest.ClientSubmit.ClientSubmitAnswer> answers,
            ResolvedScoringRules scoringRules
    ) {
        sessionAnswerRepository.deleteBySessionId(session.getId());
        if (answers == null || answers.isEmpty()) {
            return new ClientScoreSummary(0, 0, BigDecimal.ZERO);
        }

        Map<Long, Integer> orderByQuestionId = new HashMap<>();
        for (ExamQuestion examQuestion : examQuestions) {
            orderByQuestionId.put(examQuestion.getQuestionId(), examQuestion.getQuestionOrder());
        }

        Map<Long, SessionRequest.ClientSubmit.ClientSubmitAnswer> deduped = new LinkedHashMap<>();
        for (SessionRequest.ClientSubmit.ClientSubmitAnswer answer : answers) {
            if (answer != null && answer.getQuestionId() != null) {
                deduped.put(answer.getQuestionId(), answer);
            }
        }

        // Validate membership and collect answered questionIds BEFORE batch-loading
        List<Long> answeredQuestionIds = new ArrayList<>();
        for (SessionRequest.ClientSubmit.ClientSubmitAnswer answer : deduped.values()) {
            Long questionId = answer.getQuestionId();
            if (!orderByQuestionId.isEmpty() && !orderByQuestionId.containsKey(questionId)) {
                throw AppException.badRequest("Câu hỏi " + questionId + " không thuộc đề thi của phiên này");
            }
            if (answer.getSelectedOptionId() != null
                    || (answer.getAnswerPayload() != null && !answer.getAnswerPayload().isEmpty())) {
                answeredQuestionIds.add(questionId);
            }
        }

        // Batch-load Question, QuestionOption, QuestionShortAnswerKey, and QuestionMatchingItem to avoid N+1
        Map<Long, Question> questionMap = new HashMap<>();
        Map<Long, List<QuestionOption>> optionsByQuestionId = new HashMap<>();
        Map<Long, QuestionShortAnswerKey> shortAnswerKeyMap = new HashMap<>();
        Map<Long, List<QuestionMatchingItem>> matchingItemsByQuestionId = new HashMap<>();
        if (!answeredQuestionIds.isEmpty()) {
            Iterable<Question> fetchedQuestions = questionRepository.findAllById(answeredQuestionIds);
            if (fetchedQuestions != null) {
                for (Question q : fetchedQuestions) {
                    if (q != null && q.getId() != null) {
                        questionMap.put(q.getId(), q);
                    }
                }
            }
            List<QuestionOption> fetchedOptions = questionOptionRepository
                    .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(answeredQuestionIds);
            if (fetchedOptions != null) {
                for (QuestionOption opt : fetchedOptions) {
                    if (opt != null && opt.getQuestionId() != null) {
                        optionsByQuestionId.computeIfAbsent(opt.getQuestionId(), k -> new ArrayList<>()).add(opt);
                    }
                }
            }
            if (questionShortAnswerKeyRepository != null) {
                List<Long> saQuestionIds = answeredQuestionIds.stream()
                        .filter(qId -> {
                            Question q = questionMap.get(qId);
                            return q != null && q.getQuestionType() == QuestionType.SHORT_ANSWER;
                        })
                        .toList();
                if (!saQuestionIds.isEmpty()) {
                    Iterable<QuestionShortAnswerKey> fetchedKeys = questionShortAnswerKeyRepository.findAllById(saQuestionIds);
                    if (fetchedKeys != null) {
                        for (QuestionShortAnswerKey key : fetchedKeys) {
                            if (key != null && key.getQuestionId() != null) {
                                shortAnswerKeyMap.put(key.getQuestionId(), key);
                            }
                        }
                    }
                }
            }
            if (questionMatchingItemRepository != null) {
                List<Long> matchingQuestionIds = answeredQuestionIds.stream()
                        .filter(qId -> {
                            Question q = questionMap.get(qId);
                            return q != null && q.getQuestionType() == QuestionType.MATCHING;
                        })
                        .toList();
                if (!matchingQuestionIds.isEmpty()) {
                    List<QuestionMatchingItem> fetchedItems = questionMatchingItemRepository
                            .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(matchingQuestionIds);
                    if (fetchedItems != null) {
                        for (QuestionMatchingItem item : fetchedItems) {
                            if (item != null && item.getQuestionId() != null) {
                                matchingItemsByQuestionId
                                        .computeIfAbsent(item.getQuestionId(), k -> new ArrayList<>())
                                        .add(item);
                            }
                        }
                    }
                }
            }
        }

        OffsetDateTime answeredAt = OffsetDateTime.now();
        List<SessionAnswer> rows = new ArrayList<>();
        int answeredCount = 0;
        int correctCount = 0;
        BigDecimal rawScore = BigDecimal.ZERO;

        for (SessionRequest.ClientSubmit.ClientSubmitAnswer answer : deduped.values()) {
            Long questionId = answer.getQuestionId();
            Long selectedOptionId = answer.getSelectedOptionId();
            Map<String, Object> payload = answer.getAnswerPayload();
            boolean hasAnswer = selectedOptionId != null || (payload != null && !payload.isEmpty());

            int questionOrder = answer.getQuestionOrder() != null
                    ? answer.getQuestionOrder()
                    : orderByQuestionId.getOrDefault(questionId, rows.size() + 1);

            if (!hasAnswer) {
                if (Boolean.TRUE.equals(answer.getBookmarked())) {
                    rows.add(SessionAnswer.builder()
                            .sessionId(session.getId())
                            .questionId(questionId)
                            .questionOrder(questionOrder)
                            .isBookmarked(true)
                            .answeredAt(answeredAt)
                            .build());
                }
                continue;
            }

            Question question = questionMap.get(questionId);
            List<QuestionOption> options = optionsByQuestionId.getOrDefault(questionId, Collections.emptyList());
            AnswerEvaluation eval = evaluateAnswer(
                    session.getId(),
                    questionId,
                    question,
                    options,
                    shortAnswerKeyMap.get(questionId),
                    true,
                    matchingItemsByQuestionId.getOrDefault(questionId, Collections.emptyList()),
                    selectedOptionId,
                    payload,
                    false,
                    scoringRules);

            answeredCount++;
            if (Boolean.TRUE.equals(eval.isCorrect())) {
                correctCount++;
            }
            rawScore = rawScore.add(eval.rawPointsAwarded());

            rows.add(SessionAnswer.builder()
                    .sessionId(session.getId())
                    .questionId(questionId)
                    .questionOrder(questionOrder)
                    .selectedOptionId(eval.effectiveOptionId())
                    .answerPayload(payload)
                    .isCorrect(eval.isCorrect())
                    .correctSubitems(eval.correctSubitems())
                    .totalSubitems(eval.totalSubitems())
                    .rawPointsAwarded(eval.rawPointsAwarded())
                    .isBookmarked(Boolean.TRUE.equals(answer.getBookmarked()))
                    .answeredAt(answeredAt)
                    .build());
        }

        if (!rows.isEmpty()) {
            sessionAnswerRepository.saveAll(rows);
        }

        return new ClientScoreSummary(answeredCount, correctCount, rawScore);
    }

    private Optional<Boolean> parseBooleanValue(Object val) {
        if (val == null) return Optional.empty();
        if (val instanceof Boolean b) return Optional.of(b);
        if (val instanceof Number n) {
            double d = n.doubleValue();
            if (d == 1.0) return Optional.of(true);
            if (d == 0.0) return Optional.of(false);
            return Optional.empty();
        }
        String s = String.valueOf(val).trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return Optional.empty();
        return switch (s) {
            case "true", "1", "t", "d", "dung", "đúng" -> Optional.of(true);
            case "false", "0", "f", "s", "sai" -> Optional.of(false);
            default -> Optional.empty();
        };
    }

    private QuestionOptionContentResponse toOptionContent(QuestionOption option, QuestionType questionType) {
        String content = VsatFormatRules.sanitizeOptionTextForStudent(option.getOptionText(), questionType);

        return QuestionOptionContentResponse.builder()
                .id(option.getId())
                .optionLabel(option.getOptionLabel())
                .content(content)
                .imageUrl(option.getImageUrl())
                .order(option.getDisplayOrder())
                .build();
    }

    private QuestionAnswerKeyResponse toAnswerKey(
            ExamQuestion examQuestion,
            Map<Long, Question> questionMap,
            Map<Long, List<QuestionOption>> optionsByQuestionId,
            Map<Long, QuestionShortAnswerKey> shortAnswerKeyMap
    ) {
        Long questionId = examQuestion.getQuestionId();
        Question question = questionMap.get(questionId);
        if (question == null) {
            question = questionRepository.findById(questionId)
                    .orElseThrow(() -> AppException.notFound("Question", questionId));
        }
        List<QuestionOption> options = optionsByQuestionId.getOrDefault(questionId, Collections.emptyList());

        List<Long> correctOptionIds = options.stream()
                .filter(option -> Boolean.TRUE.equals(option.getIsCorrect()))
                .map(QuestionOption::getId)
                .toList();

        Map<String, Boolean> correctTrueFalse = null;
        String correctShortAnswer = null;
        Map<String, String> correctMatching = null;

        if (question.getQuestionType() != null) {
            switch (question.getQuestionType()) {
                case TRUE_FALSE -> {
                    correctTrueFalse = new LinkedHashMap<>();
                    for (int i = 0; i < options.size(); i++) {
                        QuestionOption opt = options.get(i);
                        String label = opt.getOptionLabel() != null && !opt.getOptionLabel().isBlank()
                                ? opt.getOptionLabel().trim()
                                : String.valueOf((char) ('a' + i));
                        correctTrueFalse.put(label, Boolean.TRUE.equals(opt.getIsCorrect()));
                    }
                }
                case SHORT_ANSWER -> {
                    QuestionShortAnswerKey saKey = shortAnswerKeyMap.get(questionId);
                    if (saKey != null) {
                        if (saKey.getAcceptedAnswers() != null) {
                            correctShortAnswer = saKey.getAcceptedAnswers().stream()
                                    .filter(Objects::nonNull)
                                    .map(String::trim)
                                    .filter(s -> !s.isEmpty())
                                    .findFirst()
                                    .orElse(null);
                        }
                        if (correctShortAnswer == null && saKey.getNumericValue() != null) {
                            correctShortAnswer = saKey.getNumericValue().stripTrailingZeros().toPlainString();
                        }
                    }
                    if (correctShortAnswer == null) {
                        for (QuestionOption opt : options) {
                            if (Boolean.TRUE.equals(opt.getIsCorrect()) || options.size() == 1) {
                                correctShortAnswer = opt.getOptionText() != null ? opt.getOptionText().trim() : "";
                                break;
                            }
                        }
                    }
                }
                case MATCHING -> {
                    correctMatching = new LinkedHashMap<>();
                    for (QuestionOption opt : options) {
                        String label = opt.getOptionLabel() != null ? opt.getOptionLabel().trim() : "";
                        String choiceKey = VsatFormatRules.matchTarget(opt.getOptionText());
                        correctMatching.put(label, choiceKey);
                    }
                }
                default -> {
                    // SINGLE_CHOICE: covered by correctOptionIds
                }
            }
        }

        return QuestionAnswerKeyResponse.builder()
                .questionId(questionId)
                .correctOptionIds(correctOptionIds)
                .explanation(question.getExplanation())
                .correctTrueFalse(correctTrueFalse)
                .correctShortAnswer(correctShortAnswer)
                .correctMatching(correctMatching)
                .build();
    }

    private boolean isShortAnswerEqual(String userStr, String expectedStr) {
        if (userStr == null || expectedStr == null) return false;
        String u = userStr.trim();
        String e = expectedStr.trim();
        if (u.equalsIgnoreCase(e)) return true;
        try {
            double d1 = Double.parseDouble(u);
            double d2 = Double.parseDouble(e);
            return Math.abs(d1 - d2) < 0.0001;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private Long parseLongValue(Object obj) {
        if (obj instanceof Number n) return n.longValue();
        return Long.parseLong(String.valueOf(obj).trim());
    }

    private SessionResponse.SessionInfo toSessionInfo(ExamSession session) {
        return toSessionInfo(session, List.of());
    }

    private record ResultAccess(
            boolean scoreReleased,
            boolean answersReleased,
            ResultReleasePolicy policy,
            OffsetDateTime availableAt
    ) {}

    private ResultAccess evaluateResultAccess(ExamSession session) {
        if (session.getExamWindowId() == null || examWindowRepository == null) {
            return new ResultAccess(true, true, null, null);
        }
        ExamWindow window = examWindowRepository.findById(session.getExamWindowId()).orElse(null);
        if (window == null) {
            return new ResultAccess(true, true, null, null);
        }
        ResultReleasePolicy policy = window.getResultPolicy() != null
                ? window.getResultPolicy()
                : ResultReleasePolicy.IMMEDIATE_FULL;
        boolean windowEnded = window.getEndAt() != null && !OffsetDateTime.now().isBefore(window.getEndAt());
        boolean manualReleased = Boolean.TRUE.equals(window.getResultsReleased());

        return switch (policy) {
            case IMMEDIATE_FULL -> new ResultAccess(true, true, policy, null);
            case IMMEDIATE_SCORE -> new ResultAccess(true, false, policy, null);
            case AFTER_WINDOW_SCORE -> new ResultAccess(windowEnded, false, policy, window.getEndAt());
            case AFTER_WINDOW_FULL -> new ResultAccess(windowEnded, windowEnded, policy, window.getEndAt());
            case MANUAL -> new ResultAccess(manualReleased, manualReleased, policy, null);
        };
    }

    private BigDecimal visibleScore(ExamSession session) {
        if (session.getStatus() == SessionStatus.SUBMITTED || session.getStatus() == SessionStatus.TIMED_OUT) {
            ResultAccess access = evaluateResultAccess(session);
            if (!access.scoreReleased()) {
                return null;
            }
        }
        return session.getScore();
    }

    private SessionResponse.SessionInfo toSessionInfo(
            ExamSession session,
            List<Long> orderedQuestionIds
    ) {
        ResultAccess access = evaluateResultAccess(session);
        boolean hideScore = (session.getStatus() == SessionStatus.SUBMITTED || session.getStatus() == SessionStatus.TIMED_OUT)
                && !access.scoreReleased();
        String variantCode = null;
        if (session.getVariantId() != null && examVariantRepository != null) {
            variantCode = examVariantRepository.findById(session.getVariantId())
                    .map(ExamVariant::getVariantCode)
                    .orElse(null);
        }

        return SessionResponse.SessionInfo.builder()
                .id(session.getId())
                .examId(session.getExamId())
                .mode(session.getMode().name())
                .status(session.getStatus().name())
                .score(hideScore ? null : session.getScore())
                .scorePercentage(hideScore ? null : session.getScorePercentage())
                .rawScore(hideScore ? null : session.getRawScore())
                .maxRawScore(hideScore ? null : session.getMaxRawScore())
                .correctCount(hideScore ? null : session.getCorrectCount())
                .totalQuestions(session.getTotalQuestions())
                .timeSpentSeconds(session.getTimeSpentSeconds())
                .startedAt(session.getStartedAt())
                .submittedAt(session.getSubmittedAt())
                .orderedQuestionIds(orderedQuestionIds != null ? orderedQuestionIds : List.of())
                .scoreReleased(access.scoreReleased())
                .answersReleased(access.answersReleased())
                .resultPolicy(access.policy() != null ? access.policy().name() : null)
                .resultAvailableAt(access.availableAt())
                .variantId(session.getVariantId())
                .variantCode(variantCode)
                .build();
    }

    private Long assignVariantForExam(Long userId, Long examId) {
        if (examVariantRepository == null || examId == null) {
            return null;
        }
        List<ExamVariant> variants = examVariantRepository.findByExamIdOrderByVariantCodeAsc(examId);
        if (variants == null || variants.isEmpty()) {
            return null;
        }
        List<ExamVariant> populated = variants;
        if (examVariantQuestionRepository != null) {
            List<Long> variantIds = variants.stream()
                    .map(ExamVariant::getId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!variantIds.isEmpty()) {
                Map<Long, Long> countsByVariantId = new HashMap<>();
                List<ExamVariantQuestionRepository.VariantQuestionCount> rows =
                        examVariantQuestionRepository.countByVariantIds(variantIds);
                if (rows != null) {
                    for (ExamVariantQuestionRepository.VariantQuestionCount row : rows) {
                        if (row != null && row.getVariantId() != null && row.getCount() != null) {
                            countsByVariantId.put(row.getVariantId(), row.getCount());
                        }
                    }
                }
                List<ExamVariant> withQuestions = variants.stream()
                        .filter(v -> countsByVariantId.getOrDefault(v.getId(), 0L) > 0L)
                        .toList();
                if (!withQuestions.isEmpty()) {
                    populated = withQuestions;
                }
            }
        }
        long existingCount = examSessionRepository != null ? examSessionRepository.countByExamId(examId) : 0L;
        long seed = (userId != null ? userId : 0L) + existingCount;
        int idx = Math.floorMod(seed, populated.size());
        return populated.get(idx).getId();
    }

    private List<Long> orderedQuestionIdsForSession(ExamSession session) {
        if (session.getVariantId() != null && examVariantQuestionRepository != null) {
            List<ExamVariantQuestion> vqs = examVariantQuestionRepository
                    .findByVariantIdOrderByQuestionOrderAsc(session.getVariantId());
            if (vqs != null && !vqs.isEmpty()) {
                Map<Long, Long> eqToQuestionId = new HashMap<>();
                for (ExamQuestion eq : examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(session.getExamId())) {
                    eqToQuestionId.put(eq.getId(), eq.getQuestionId());
                }
                List<Long> permuted = vqs.stream()
                        .map(vq -> eqToQuestionId.get(vq.getExamQuestionId()))
                        .filter(Objects::nonNull)
                        .toList();
                if (!permuted.isEmpty()) {
                    return permuted;
                }
            }
        }
        return orderedQuestionIdsForExam(session.getExamId());
    }

    private List<QuestionOptionContentResponse> reorderMcqOptions(
            List<QuestionOptionContentResponse> options,
            List<Long> optionOrder
    ) {
        Map<Long, QuestionOptionContentResponse> byId = new LinkedHashMap<>();
        for (QuestionOptionContentResponse opt : options) {
            byId.put(opt.getId(), opt);
        }
        List<QuestionOptionContentResponse> ordered = new ArrayList<>(options.size());
        for (Long id : optionOrder) {
            QuestionOptionContentResponse found = byId.remove(id);
            if (found != null) {
                ordered.add(found);
            }
        }
        ordered.addAll(byId.values());

        List<QuestionOptionContentResponse> relabeled = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            QuestionOptionContentResponse o = ordered.get(i);
            String label = String.valueOf((char) ('A' + i));
            relabeled.add(QuestionOptionContentResponse.builder()
                    .id(o.getId())
                    .optionLabel(label)
                    .content(o.getContent())
                    .imageUrl(o.getImageUrl())
                    .order(i + 1)
                    .build());
        }
        return relabeled;
    }

    private List<SessionQuestionContentResponse.MatchingChoiceDto> reorderMatchingChoices(
            List<SessionQuestionContentResponse.MatchingChoiceDto> choices,
            List<String> subitemOrder
    ) {
        Map<String, SessionQuestionContentResponse.MatchingChoiceDto> byKey = new LinkedHashMap<>();
        for (SessionQuestionContentResponse.MatchingChoiceDto c : choices) {
            byKey.put(c.getKey(), c);
        }
        List<SessionQuestionContentResponse.MatchingChoiceDto> ordered = new ArrayList<>(choices.size());
        for (String key : subitemOrder) {
            SessionQuestionContentResponse.MatchingChoiceDto found = byKey.remove(key);
            if (found != null) {
                ordered.add(found);
            }
        }
        ordered.addAll(byKey.values());
        return ordered;
    }

    private List<Long> orderedQuestionIdsForExam(Long examId) {
        return examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(examId)
                .stream()
                .map(ExamQuestion::getQuestionId)
                .toList();
    }

    private ExamSession loadOwnedSession(Long sessionId, Long currentUserId) {
        ExamSession session = examSessionRepository.findById(sessionId)
                .orElseThrow(() -> AppException.notFound("ExamSession", sessionId));
        if (!session.getUserId().equals(currentUserId)) {
            throw AppException.sessionForbidden();
        }
        return session;
    }

    private ExamSession loadOwnedSessionForUpdate(Long sessionId, Long currentUserId) {
        Optional<ExamSession> sessionOpt = examSessionRepository.findByIdForUpdate(sessionId);
        if (sessionOpt == null || sessionOpt.isEmpty()) {
            sessionOpt = examSessionRepository.findById(sessionId);
        }
        ExamSession session = (sessionOpt != null ? sessionOpt : Optional.<ExamSession>empty())
                .orElseThrow(() -> AppException.notFound("ExamSession", sessionId));
        if (!session.getUserId().equals(currentUserId)) {
            throw AppException.sessionForbidden();
        }
        return session;
    }

    private OffsetDateTime computeSessionDeadline(OffsetDateTime startedAt, Exam exam, ExamWindow window) {
        OffsetDateTime examDeadline = null;
        if (exam != null && exam.getDurationMinutes() != null && exam.getDurationMinutes() > 0) {
            examDeadline = startedAt.plusMinutes(exam.getDurationMinutes());
        }
        if (window != null && Boolean.TRUE.equals(window.getHardStopAtEnd()) && window.getEndAt() != null) {
            int grace = window.getGracePeriodMinutes() != null ? window.getGracePeriodMinutes() : 0;
            OffsetDateTime windowCutoff = window.getEndAt().plusMinutes(grace);
            if (examDeadline == null || windowCutoff.isBefore(examDeadline)) {
                return windowCutoff;
            }
        }
        return examDeadline;
    }

    private boolean isOfflineAllowed(ExamSession session) {
        if (session.getExamWindowId() == null || examWindowRepository == null) {
            return false;
        }
        return examWindowRepository.findById(session.getExamWindowId())
                .map(w -> Boolean.TRUE.equals(w.getAllowOffline()))
                .orElse(false);
    }

    private int resolveSubmittedTimeSpent(
            ExamSession session,
            Integer clientTimeSpentSeconds,
            boolean allowOffline,
            OffsetDateTime now
    ) {
        if (!allowOffline && session.getStartedAt() != null) {
            long elapsed = Math.max(0L, java.time.Duration.between(session.getStartedAt(), now).getSeconds());
            if (examRepository != null && session.getExamId() != null) {
                Exam exam = examRepository.findById(session.getExamId()).orElse(null);
                if (exam != null && exam.getDurationMinutes() != null && exam.getDurationMinutes() > 0) {
                    long maxAllowed = exam.getDurationMinutes() * 60L + SUBMIT_DEADLINE_GRACE_SECONDS;
                    elapsed = Math.min(elapsed, maxAllowed);
                }
            }
            return (int) Math.min(elapsed, Integer.MAX_VALUE);
        }
        int requested = clientTimeSpentSeconds != null ? Math.max(0, clientTimeSpentSeconds) : 0;
        if (examRepository != null && session.getExamId() != null) {
            Exam exam = examRepository.findById(session.getExamId()).orElse(null);
            if (exam != null && exam.getDurationMinutes() != null && exam.getDurationMinutes() > 0) {
                int maxAllowed = (int) Math.min(exam.getDurationMinutes() * 60L + SUBMIT_DEADLINE_GRACE_SECONDS, Integer.MAX_VALUE);
                return Math.min(requested, maxAllowed);
            }
        }
        return requested;
    }

    private void requireStatus(ExamSession session, SessionStatus requiredStatus) {
        if (session.getStatus() != requiredStatus) {
            throw AppException.badRequest(
                    "Session must be " + requiredStatus + " (current: " + session.getStatus() + ")");
        }
    }

    private ExamQuestion findExamQuestion(Long examId, Long questionId) {
        return examQuestionRepository.findByExamIdAndQuestionId(examId, questionId)
                .orElseThrow(() -> AppException.notFound("ExamQuestion", questionId));
    }


    private String normalizeDeviceType(String rawDeviceType) {
        if (rawDeviceType == null || rawDeviceType.isBlank()) {
            return "ANDROID";
        }
        String normalized = rawDeviceType.trim().toUpperCase(Locale.ROOT);
        return ALLOWED_DEVICE_TYPES.contains(normalized) ? normalized : "ANDROID";
    }

    private void evictLeaderboardCache() {
        if (cacheManager == null) {
            return;
        }
        Runnable evictTask = () -> {
            Cache cache = cacheManager.getCache("leaderboard");
            if (cache != null) {
                cache.clear();
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evictTask.run();
                }
            });
        } else {
            evictTask.run();
        }
    }

    private QuestionGroupResponse toQuestionGroupResponse(QuestionGroup g) {
        return toQuestionGroupResponse(g, false);
    }

    private QuestionGroupResponse toQuestionGroupResponse(QuestionGroup g, boolean allowProtectedAudioPreview) {
        if (g == null) return null;
        boolean audioProtected = g.getAudioObjectKey() != null && !g.getAudioObjectKey().isBlank();
        String audioUrl = g.getAudioUrl();
        if (audioProtected) {
            audioUrl = (allowProtectedAudioPreview && mediaStorageService != null)
                    ? mediaStorageService.createPresignedGetUrl(g.getAudioObjectKey()).url()
                    : null;
        }
        return QuestionGroupResponse.builder()
                .id(g.getId())
                .code(g.getCode())
                .subjectId(g.getSubjectId())
                .title(g.getTitle())
                .passageText(g.getPassageText())
                .passageHtml(g.getPassageHtml())
                .imageUrl(g.getImageUrl())
                .audioUrl(audioUrl)
                .audioObjectKey(null)
                .audioProtected(audioProtected)
                .audioDurationSec(g.getAudioDurationSec())
                .maxPlays(g.getMaxPlays() != null ? g.getMaxPlays() : 2)
                .build();
    }
}
