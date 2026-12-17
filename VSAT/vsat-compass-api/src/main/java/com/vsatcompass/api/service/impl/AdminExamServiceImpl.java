package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.AdminExamCreateRequest;
import com.vsatcompass.api.dto.request.AdminExamUpdateRequest;
import com.vsatcompass.api.dto.request.GenerateByMatrixRequest;
import com.vsatcompass.api.dto.request.GenerateVariantsRequest;
import com.vsatcompass.api.dto.response.AdminExamResponse;
import com.vsatcompass.api.dto.response.AdminExamSummaryResponse;
import com.vsatcompass.api.dto.response.BlueprintResponse;
import com.vsatcompass.api.dto.response.ExamQuestionDetailResponse;
import com.vsatcompass.api.dto.response.ExamVariantResponse;
import com.vsatcompass.api.dto.response.MatrixGenerateResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamBlueprint;
import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.ExamSection;
import com.vsatcompass.api.entity.ExamVariant;
import com.vsatcompass.api.entity.ExamVariantQuestion;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionMatchingChoice;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.ScoringProfile;
import com.vsatcompass.api.entity.Subject;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamBlueprintRepository;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamSectionRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamVariantQuestionRepository;
import com.vsatcompass.api.repository.ExamVariantRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.ScoringProfileRepository;
import com.vsatcompass.api.repository.SubjectRepository;
import com.vsatcompass.api.service.AdminExamService;
import com.vsatcompass.api.service.AuditLogService;
import com.vsatcompass.api.util.SecurityUtils;
import com.vsatcompass.api.util.VsatFormatRules;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminExamServiceImpl implements AdminExamService {

    private static final Pattern EXAM_CODE_PATTERN =
            Pattern.compile("^[A-Z][A-Z0-9_]{2,49}$");

    private final ExamRepository examRepository;
    private final ExamQuestionRepository examQuestionRepository;
    private final QuestionRepository questionRepository;
    private final SubjectRepository subjectRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final ExamBlueprintRepository examBlueprintRepository;

    @Autowired(required = false)
    private ExamSectionRepository examSectionRepository;

    @Autowired(required = false)
    private ScoringProfileRepository scoringProfileRepository;

    @Autowired(required = false)
    private ExamVariantRepository examVariantRepository;

    @Autowired(required = false)
    private ExamVariantQuestionRepository examVariantQuestionRepository;

    @Autowired(required = false)
    private QuestionMatchingChoiceRepository questionMatchingChoiceRepository;

    @Autowired(required = false)
    private ExamSessionRepository examSessionRepository;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    // ---------- LIST ----------
    @Override
    public Page<AdminExamSummaryResponse> listAdminExams(
            ExamStatus status, Long subjectId, Pageable pageable) {
        Page<Exam> exams;
        if (status != null && subjectId != null) {
            exams = examRepository.findByStatusAndSubjectId(status, subjectId, pageable);
        } else if (status != null) {
            exams = examRepository.findByStatus(status, pageable);
        } else if (subjectId != null) {
            exams = examRepository.findBySubjectId(subjectId, pageable);
        } else {
            exams = examRepository.findAll(pageable);
        }
        Map<Long, Integer> counts = batchQuestionCounts(exams.getContent());
        return exams.map(exam -> toSummaryResponse(exam, counts.getOrDefault(exam.getId(), 0)));
    }

    // ---------- GET ----------
    @Override
    public AdminExamResponse getAdminExam(Long id) {
        Exam exam = examRepository.findById(id)
                .orElseThrow(() -> AppException.notFound("Exam", id));
        return toAdminResponse(exam);
    }

    // ---------- CREATE ----------
    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse createExam(Long currentUserId, AdminExamCreateRequest req) {
        validateExamCode(req.getExamCode());
        BigDecimal normalizedPrice = validateAndNormalizePricing(req.getPricingType(), req.getPrice());
        Subject subject = loadActiveSubject(req.getSubjectId());

        int expectedDuration = VsatFormatRules.expectedDuration(subject.getCode());
        if (req.getDurationMinutes() == null || !req.getDurationMinutes().equals(expectedDuration)) {
            throw AppException.validationFailed("Invalid duration: subject " + subject.getCode()
                    + " requires " + expectedDuration + " minutes, got " + req.getDurationMinutes());
        }

        if (examRepository.existsByExamCode(req.getExamCode())) {
            throw AppException.conflict("Exam code already exists: " + req.getExamCode());
        }

        Long scoringProfileId = resolveRequestedScoringProfileId(
                req.getScoringProfileId(), req.getScoringProfileCode(), subject.getId());

        Exam exam = Exam.builder()
                .examCode(req.getExamCode())
                .title(req.getTitle())
                .subjectId(subject.getId())
                .scoringProfileId(scoringProfileId)
                .description(req.getDescription())
                .questionCount(0)
                .durationMinutes(req.getDurationMinutes())
                .difficulty(req.getDifficulty())
                .pricingType(req.getPricingType())
                .price(normalizedPrice)
                .status(ExamStatus.DRAFT)
                .tags(req.getTags())
                .publishDate(null)
                .createdBy(currentUserId)
                .reviewedBy(null)
                .version(1)
                .totalAttempts(0)
                .avgScore(null)
                .build();

        Exam saved = examRepository.save(exam);
        log.info("Admin exam created id={} code={} by user={}",
                saved.getId(), saved.getExamCode(), currentUserId);
        return toAdminResponse(saved);
    }

    // ---------- UPDATE ----------
    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse updateExam(Long id, AdminExamUpdateRequest req) {
        Exam exam = examRepository.findById(id)
                .orElseThrow(() -> AppException.notFound("Exam", id));

        if (req.getLockVersion() != null && !req.getLockVersion().equals(exam.getLockVersion())) {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(Exam.class, exam.getId());
        }

        if (!isMetadataEditable(exam.getStatus())) {
            throw new AppException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Cannot edit exam metadata in status " + exam.getStatus()
                            + ". Only DRAFT or HIDDEN exams allow metadata edits in this batch.");
        }

        if (req.getPricingType() != null || req.getPrice() != null) {
            ExamPricingType effectivePricingType =
                    req.getPricingType() != null ? req.getPricingType() : exam.getPricingType();
            BigDecimal effectivePrice =
                    req.getPrice() != null ? req.getPrice() : exam.getPrice();
            BigDecimal normalizedPrice = validateAndNormalizePricing(effectivePricingType, effectivePrice);
            exam.setPricingType(effectivePricingType);
            exam.setPrice(normalizedPrice);
        }

        Long effectiveSubjectId =
                req.getSubjectId() != null ? req.getSubjectId() : exam.getSubjectId();
        Subject subject = loadActiveSubject(effectiveSubjectId);
        if (!subject.getId().equals(exam.getSubjectId())) {
            exam.setSubjectId(subject.getId());
            if (req.getScoringProfileId() == null && (req.getScoringProfileCode() == null || req.getScoringProfileCode().isBlank())) {
                Long newProfileId = resolveScoringProfileIdForSubject(subject.getId());
                if (newProfileId != null) {
                    exam.setScoringProfileId(newProfileId);
                }
            }
        }
        if (req.getScoringProfileId() != null || (req.getScoringProfileCode() != null && !req.getScoringProfileCode().isBlank())) {
            exam.setScoringProfileId(resolveRequestedScoringProfileId(
                    req.getScoringProfileId(), req.getScoringProfileCode(), subject.getId()));
        }

        Integer effectiveDuration =
                req.getDurationMinutes() != null ? req.getDurationMinutes() : exam.getDurationMinutes();
        int expectedDuration = VsatFormatRules.expectedDuration(subject.getCode());
        if (effectiveDuration == null || !effectiveDuration.equals(expectedDuration)) {
            throw AppException.validationFailed("Invalid duration: subject " + subject.getCode()
                    + " requires " + expectedDuration + " minutes, got " + effectiveDuration);
        }
        exam.setDurationMinutes(effectiveDuration);

        if (req.getTitle() != null) exam.setTitle(req.getTitle());
        if (req.getDescription() != null) exam.setDescription(req.getDescription());
        if (req.getDifficulty() != null) exam.setDifficulty(req.getDifficulty());
        if (req.getTags() != null) exam.setTags(req.getTags());

        Exam saved = examRepository.save(exam);
        log.info("Admin exam updated id={} code={}", saved.getId(), saved.getExamCode());
        return toAdminResponse(saved);
    }

    // ---------- DISCARD ----------
    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public void discardDraftExam(Long examId) {
        Exam exam = loadExam(examId);
        requireStatus(exam, ExamStatus.DRAFT, "discard draft exam");

        // Clear persisted variants before deleting exam so exam_variant_questions FK does not block cascade
        clearPersistedVariants(examId);
        examRepository.delete(exam);
        log.info("Admin draft exam discarded examId={} code={}", examId, exam.getExamCode());
    }

    private void clearPersistedVariants(Long examId) {
        if (examVariantRepository != null) {
            examVariantRepository.deleteByExamId(examId);
            examVariantRepository.flush();
        }
    }

    // ---------- COMPOSITION ----------
    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse addQuestion(Long examId, Long questionId) {
        Exam exam = loadExam(examId);
        requireDraftCompositionState(exam, "add questions to");

        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> AppException.notFound("Question", questionId));
        validateComposableQuestion(question);

        if (question.getSubjectId() == null || !question.getSubjectId().equals(exam.getSubjectId())) {
            throw AppException.validationFailed("Question subject (" + question.getSubjectId()
                    + ") does not match exam subject (" + exam.getSubjectId() + ")");
        }

        if (examQuestionRepository.existsByExamIdAndQuestionId(examId, questionId)) {
            throw AppException.conflict(
                    "Question " + questionId + " already exists in exam " + examId);
        }

        Integer maxOrder = examQuestionRepository.findMaxQuestionOrderByExamId(examId);
        examQuestionRepository.save(ExamQuestion.builder()
                .examId(examId)
                .questionId(questionId)
                .questionOrder((maxOrder == null ? 0 : maxOrder) + 1)
                .maxRawScore(VsatFormatRules.pointsFor(question.getQuestionType()))
                .build());

        syncQuestionCount(exam);
        Exam saved = examRepository.save(exam);
        log.info("Admin exam question added examId={} questionId={}", examId, questionId);
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse removeQuestion(Long examId, Long questionId) {
        Exam exam = loadExam(examId);
        requireDraftCompositionState(exam, "remove questions from");

        // Invalidate existing draft variants before removing the exam_question row
        clearPersistedVariants(examId);
        int deleted = examQuestionRepository.deleteByExamIdAndQuestionId(examId, questionId);
        if (deleted == 0) {
            throw AppException.notFound("ExamQuestion",
                    "examId=" + examId + ", questionId=" + questionId);
        }

        syncQuestionCount(exam);
        Exam saved = examRepository.save(exam);
        log.info("Admin exam question removed examId={} questionId={}", examId, questionId);
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse reorderQuestions(Long examId, List<Long> questionIds) {
        Exam exam = loadExam(examId);
        requireDraftCompositionState(exam, "reorder questions in");

        List<ExamQuestion> currentMappings =
                examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(examId);
        validateReorderRequest(questionIds, currentMappings);

        List<Question> questions = questionRepository.findAllById(questionIds);
        Map<Long, Question> questionMap = questions.stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        int lastPartIndex = -1;
        for (Long qId : questionIds) {
            Question q = questionMap.get(qId);
            if (q != null && q.getQuestionType() != null) {
                int pIndex = VsatFormatRules.partIndex(q.getQuestionType());
                if (pIndex < 0 || (lastPartIndex >= 0 && pIndex < lastPartIndex)) {
                    throw AppException.validationFailed("Question order violates section sequence: " + q.getQuestionType()
                            + " cannot appear after section index " + lastPartIndex);
                }
                lastPartIndex = pIndex;
            }
        }

        examQuestionRepository.moveQuestionOrdersToTemporaryNegativeRange(examId);
        for (int i = 0; i < questionIds.size(); i++) {
            examQuestionRepository.updateQuestionOrder(examId, questionIds.get(i), i + 1);
        }

        log.info("Admin exam questions reordered examId={} count={}", examId, questionIds.size());
        return toAdminResponse(exam);
    }

    // ---------- WORKFLOW ----------
    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse submitReview(Long examId) {
        Exam exam = loadExam(examId);
        requireStatus(exam, ExamStatus.DRAFT, "submit exam for review");

        exam.setStatus(ExamStatus.PENDING_REVIEW);
        Exam saved = examRepository.save(exam);
        log.info("Admin exam submitted for review examId={}", examId);
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse publish(Long currentUserId, Long examId) {
        Exam exam = loadExam(examId);
        if (exam.getStatus() != ExamStatus.PENDING_REVIEW
                && exam.getStatus() != ExamStatus.HIDDEN) {
            throw invalidState("Cannot publish exam in status " + exam.getStatus()
                    + ". Only PENDING_REVIEW or HIDDEN exams can be published.");
        }

        validatePublishReadiness(exam);
        syncExamSections(exam);

        ExamStatus previousStatus = exam.getStatus();
        exam.setStatus(ExamStatus.PUBLISHED);
        exam.setReviewedBy(currentUserId);
        exam.setPublishDate(OffsetDateTime.now(ZoneOffset.UTC));
        Exam saved = examRepository.save(exam);
        log.info("Admin exam published examId={} reviewer={}", examId, currentUserId);
        if (auditLogService != null) {
            auditLogService.record(
                    currentUserId,
                    AuditAction.PUBLISH,
                    "EXAM",
                    saved.getId(),
                    Map.of("status", previousStatus.name()),
                    Map.of("status", ExamStatus.PUBLISHED.name(), "examCode", saved.getExamCode()),
                    "Phát hành đề thi"
            );
        }
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse hide(Long examId) {
        Exam exam = loadExam(examId);
        requireStatus(exam, ExamStatus.PUBLISHED, "hide exam");

        exam.setStatus(ExamStatus.HIDDEN);
        Exam saved = examRepository.save(exam);
        log.info("Admin exam hidden examId={}", examId);
        if (auditLogService != null) {
            auditLogService.record(
                    AuditAction.UNPUBLISH,
                    "EXAM",
                    saved.getId(),
                    Map.of("status", ExamStatus.PUBLISHED.name()),
                    Map.of("status", ExamStatus.HIDDEN.name(), "examCode", saved.getExamCode()),
                    "Ẩn đề thi khỏi danh mục công khai"
            );
        }
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse archive(Long examId) {
        Exam exam = loadExam(examId);
        if (exam.getStatus() != ExamStatus.PUBLISHED && exam.getStatus() != ExamStatus.HIDDEN) {
            throw invalidState("Cannot archive exam in status " + exam.getStatus()
                    + ". Only PUBLISHED or HIDDEN exams can be archived.");
        }

        ExamStatus previousStatus = exam.getStatus();
        exam.setStatus(ExamStatus.ARCHIVED);
        Exam saved = examRepository.save(exam);
        log.info("Admin exam archived examId={}", examId);
        if (auditLogService != null) {
            auditLogService.record(
                    AuditAction.UPDATE,
                    "EXAM",
                    saved.getId(),
                    Map.of("status", previousStatus.name()),
                    Map.of("status", ExamStatus.ARCHIVED.name(), "examCode", saved.getExamCode()),
                    "Lưu trữ đề thi"
            );
        }
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse rejectReview(Long examId) {
        Exam exam = loadExam(examId);
        requireStatus(exam, ExamStatus.PENDING_REVIEW, "reject exam review");

        exam.setStatus(ExamStatus.DRAFT);
        Exam saved = examRepository.save(exam);
        log.info("Admin exam review rejected examId={}", examId);
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public AdminExamResponse returnToDraft(Long examId) {
        Exam exam = loadExam(examId);
        requireStatus(exam, ExamStatus.HIDDEN, "return exam to draft");

        exam.setStatus(ExamStatus.DRAFT);
        Exam saved = examRepository.save(exam);
        log.info("Admin exam returned to draft examId={}", examId);
        return toAdminResponse(saved);
    }

    // ---------- NEW: DETAILS, VARIANTS & MATRIX GENERATION ----------
    @Override
    public List<ExamQuestionDetailResponse> getExamQuestions(Long examId) {
        List<ExamQuestion> mappings =
                examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(examId);
        if (mappings == null || mappings.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> questionIds = mappings.stream()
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
        Map<Long, List<QuestionOption>> optionsByQuestionId = batchOptionsByQuestionIds(questionIds);

        List<ExamQuestionDetailResponse> result = new ArrayList<>(mappings.size());
        for (ExamQuestion eq : mappings) {
            Question q = questionMap.get(eq.getQuestionId());
            if (q == null) continue;
            List<QuestionOption> options = optionsByQuestionId.getOrDefault(q.getId(), Collections.emptyList());
            List<ExamQuestionDetailResponse.OptionItem> optionItems = options.stream()
                    .map(opt -> ExamQuestionDetailResponse.OptionItem.builder()
                            .id(opt.getId())
                            .optionLabel(opt.getOptionLabel())
                            .optionText(opt.getOptionText())
                            .isCorrect(opt.getIsCorrect())
                            .build())
                    .toList();

            result.add(ExamQuestionDetailResponse.builder()
                    .id(eq.getId())
                    .examId(examId)
                    .questionId(q.getId())
                    .questionOrder(eq.getQuestionOrder())
                    .questionCode(q.getQuestionCode())
                    .questionText(q.getQuestionText())
                    .questionType(q.getQuestionType())
                    .difficulty(q.getDifficulty())
                    .maxRawScore(eq.getMaxRawScore() != null ? eq.getMaxRawScore() : VsatFormatRules.pointsFor(q.getQuestionType()))
                    .options(optionItems)
                    .build());
        }
        return result;
    }

    @Override
    public List<ExamVariantResponse> getExamVariants(Long examId) {
        Exam exam = loadExam(examId);
        if (examVariantRepository == null) {
            return List.of();
        }
        List<ExamVariant> variants = examVariantRepository.findByExamIdOrderByVariantCodeAsc(examId);
        if (variants == null || variants.isEmpty()) {
            return List.of();
        }
        int fallbackCount = exam.getQuestionCount() != null ? exam.getQuestionCount() : 0;
        Map<Long, Long> countsByVariantId = null;
        if (examVariantQuestionRepository != null) {
            countsByVariantId = new HashMap<>();
            List<Long> variantIds = variants.stream()
                    .map(ExamVariant::getId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!variantIds.isEmpty()) {
                List<ExamVariantQuestionRepository.VariantQuestionCount> rows =
                        examVariantQuestionRepository.countByVariantIds(variantIds);
                if (rows != null) {
                    for (ExamVariantQuestionRepository.VariantQuestionCount row : rows) {
                        if (row != null && row.getVariantId() != null && row.getCount() != null) {
                            countsByVariantId.put(row.getVariantId(), row.getCount());
                        }
                    }
                }
            }
        }
        List<ExamVariantResponse> list = new ArrayList<>(variants.size());
        for (ExamVariant v : variants) {
            int qCount = countsByVariantId != null
                    ? countsByVariantId.getOrDefault(v.getId(), 0L).intValue()
                    : fallbackCount;
            list.add(ExamVariantResponse.builder()
                    .id(v.getId())
                    .examId(v.getExamId())
                    .variantCode(v.getVariantCode())
                    .randomSeed(v.getRandomSeed())
                    .contentHash(v.getContentHash())
                    .questionCount(qCount)
                    .createdAt(v.getCreatedAt())
                    .build());
        }
        return list;
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public List<ExamVariantResponse> generateVariants(Long examId, GenerateVariantsRequest req) {
        Exam exam = loadExam(examId);
        int count = req != null && req.getVariantCount() != null ? req.getVariantCount() : 4;
        if (count < 1 || count > 20) {
            throw AppException.badRequest("Số lượng mã đề hoán vị phải từ 1 đến 20");
        }
        if (examSessionRepository != null && examSessionRepository.existsByExamId(examId)) {
            throw AppException.conflict("Không thể sinh lại mã đề khi đề thi đã có thí sinh làm bài");
        }

        boolean shuffleQuestions = req == null || !Boolean.FALSE.equals(req.getShuffleQuestions());
        boolean shuffleMcq = req == null || !Boolean.FALSE.equals(req.getShuffleMcq());
        boolean shuffleMatching = req == null || !Boolean.FALSE.equals(req.getShuffleMatching());
        String seedBase = req != null && req.getRandomSeed() != null && !req.getRandomSeed().isBlank()
                ? req.getRandomSeed().trim()
                : "seed_" + exam.getExamCode();

        List<ExamQuestion> examQuestions = examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(examId);
        if (examQuestions == null) {
            examQuestions = List.of();
        }

        Map<Long, Question> questionMap = new LinkedHashMap<>();
        Map<Long, List<Long>> optionIdsByQuestion = new LinkedHashMap<>();
        Map<Long, List<String>> matchingKeysByQuestion = new LinkedHashMap<>();
        if (!examQuestions.isEmpty()) {
            List<Long> qIds = examQuestions.stream().map(ExamQuestion::getQuestionId).distinct().toList();
            for (Question q : questionRepository.findAllById(qIds)) {
                questionMap.put(q.getId(), q);
            }
            List<Long> mcqIds = qIds.stream()
                    .filter(qId -> {
                        Question q = questionMap.get(qId);
                        return q != null && q.getQuestionType() == QuestionType.SINGLE_CHOICE;
                    })
                    .toList();
            if (!mcqIds.isEmpty()) {
                Map<Long, List<QuestionOption>> mcqOpts = batchOptionsByQuestionIds(mcqIds);
                for (Long qId : mcqIds) {
                    List<Long> optIds = mcqOpts.getOrDefault(qId, Collections.emptyList()).stream()
                            .map(QuestionOption::getId)
                            .toList();
                    optionIdsByQuestion.put(qId, optIds);
                }
            }
            List<Long> matchingIds = qIds.stream()
                    .filter(qId -> {
                        Question q = questionMap.get(qId);
                        return q != null && q.getQuestionType() == QuestionType.MATCHING;
                    })
                    .toList();
            if (!matchingIds.isEmpty() && questionMatchingChoiceRepository != null) {
                List<QuestionMatchingChoice> fetchedChoices = questionMatchingChoiceRepository
                        .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(matchingIds);
                if (fetchedChoices != null) {
                    for (QuestionMatchingChoice choice : fetchedChoices) {
                        if (choice != null && choice.getQuestionId() != null) {
                            matchingKeysByQuestion
                                    .computeIfAbsent(choice.getQuestionId(), k -> new ArrayList<>())
                                    .add(choice.getChoiceKey());
                        }
                    }
                }
            }
        }

        if (examVariantRepository != null) {
            examVariantRepository.deleteByExamId(examId);
            examVariantRepository.flush();
        }

        List<List<List<ExamQuestion>>> sectionBlocks = partitionExamQuestionsBySectionAndGroup(examQuestions, questionMap);

        List<ExamVariantResponse> result = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            String variantCode = String.valueOf(100 + i);
            String fullSeed = seedBase + "_" + variantCode;
            if (fullSeed.length() > 100) {
                fullSeed = fullSeed.substring(0, 100);
            }
            Random rng = new Random(seedToLong(fullSeed));

            List<ExamQuestion> orderedForVariant = new ArrayList<>(examQuestions.size());
            for (List<List<ExamQuestion>> blocksInSection : sectionBlocks) {
                List<List<ExamQuestion>> workingBlocks = new ArrayList<>(blocksInSection);
                if (shuffleQuestions && workingBlocks.size() > 1) {
                    Collections.shuffle(workingBlocks, rng);
                }
                for (List<ExamQuestion> block : workingBlocks) {
                    orderedForVariant.addAll(block);
                }
            }

            List<ExamVariantQuestion> variantQuestions = new ArrayList<>(orderedForVariant.size());
            StringBuilder canonical = new StringBuilder();
            if (orderedForVariant.isEmpty()) {
                canonical.append(fullSeed).append(":empty");
            } else {
                int qOrder = 1;
                for (ExamQuestion eq : orderedForVariant) {
                    Question q = questionMap.get(eq.getQuestionId());
                    QuestionType qType = q != null ? q.getQuestionType() : null;

                    List<Long> optOrder = null;
                    if (shuffleMcq && qType == QuestionType.SINGLE_CHOICE) {
                        List<Long> baseOpts = optionIdsByQuestion.getOrDefault(eq.getQuestionId(), List.of());
                        if (baseOpts.size() > 1) {
                            optOrder = new ArrayList<>(baseOpts);
                            Collections.shuffle(optOrder, rng);
                        }
                    }

                    List<String> subOrder = null;
                    if (shuffleMatching && qType == QuestionType.MATCHING) {
                        List<String> baseKeys = matchingKeysByQuestion.getOrDefault(eq.getQuestionId(), List.of());
                        if (baseKeys.size() > 1) {
                            subOrder = new ArrayList<>(baseKeys);
                            Collections.shuffle(subOrder, rng);
                        }
                    }

                    canonical.append(eq.getId()).append(':')
                            .append(optOrder != null ? optOrder : "").append(':')
                            .append(subOrder != null ? subOrder : "").append(';');

                    variantQuestions.add(ExamVariantQuestion.builder()
                            .examQuestionId(eq.getId())
                            .questionOrder(qOrder++)
                            .optionOrder(optOrder)
                            .subitemOrder(subOrder)
                            .build());
                }
            }

            String contentHash = sha256HexPrefix(canonical.toString(), 16);
            if (examVariantRepository != null) {
                ExamVariant savedVariant = examVariantRepository.save(ExamVariant.builder()
                        .examId(examId)
                        .variantCode(variantCode)
                        .randomSeed(fullSeed)
                        .contentHash(contentHash)
                        .build());
                if (examVariantQuestionRepository != null && !variantQuestions.isEmpty()) {
                    for (ExamVariantQuestion vq : variantQuestions) {
                        vq.setVariantId(savedVariant.getId());
                    }
                    examVariantQuestionRepository.saveAll(variantQuestions);
                }
                result.add(ExamVariantResponse.builder()
                        .id(savedVariant.getId())
                        .examId(examId)
                        .variantCode(savedVariant.getVariantCode())
                        .randomSeed(savedVariant.getRandomSeed())
                        .contentHash(savedVariant.getContentHash())
                        .questionCount(variantQuestions.size())
                        .createdAt(savedVariant.getCreatedAt())
                        .build());
            } else {
                result.add(ExamVariantResponse.builder()
                        .id((long) (examId * 1000 + i))
                        .examId(examId)
                        .variantCode(variantCode)
                        .randomSeed(fullSeed)
                        .contentHash(contentHash)
                        .questionCount(variantQuestions.size())
                        .createdAt(OffsetDateTime.now(ZoneOffset.UTC))
                        .build());
            }
        }
        log.info("Admin generated {} variants for examId={} (questions={})", count, examId, examQuestions.size());
        return result;
    }

    private List<List<List<ExamQuestion>>> partitionExamQuestionsBySectionAndGroup(
            List<ExamQuestion> examQuestions,
            Map<Long, Question> questionMap
    ) {
        if (examQuestions.isEmpty()) {
            return List.of();
        }
        TreeMap<Integer, List<ExamQuestion>> byPart = new TreeMap<>();
        for (ExamQuestion eq : examQuestions) {
            Question q = questionMap.get(eq.getQuestionId());
            int idx = q != null ? VsatFormatRules.partIndex(q.getQuestionType()) : -1;
            int bucket = idx >= 0 ? idx : 99;
            byPart.computeIfAbsent(bucket, k -> new ArrayList<>()).add(eq);
        }

        List<List<List<ExamQuestion>>> sections = new ArrayList<>();
        for (List<ExamQuestion> sectionList : byPart.values()) {
            List<List<ExamQuestion>> blocks = new ArrayList<>();
            Map<Long, List<ExamQuestion>> groupBuckets = new LinkedHashMap<>();
            for (ExamQuestion eq : sectionList) {
                Question q = questionMap.get(eq.getQuestionId());
                Long groupId = q != null ? q.getQuestionGroupId() : null;
                if (groupId == null) {
                    blocks.add(List.of(eq));
                } else {
                    List<ExamQuestion> bucket = groupBuckets.get(groupId);
                    if (bucket == null) {
                        bucket = new ArrayList<>();
                        groupBuckets.put(groupId, bucket);
                        blocks.add(bucket);
                    }
                    bucket.add(eq);
                }
            }
            sections.add(blocks);
        }
        return sections;
    }

    private static long seedToLong(String seed) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(seed.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest, 0, Long.BYTES).getLong();
        } catch (NoSuchAlgorithmException e) {
            return seed.hashCode();
        }
    }

    private static String sha256HexPrefix(String input, int hexLength) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hexLength);
            for (int i = 0; i < digest.length && sb.length() < hexLength; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return sb.substring(0, Math.min(hexLength, sb.length()));
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public MatrixGenerateResponse generateByMatrix(GenerateByMatrixRequest req) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        AdminExamCreateRequest createReq = req.getExam();
        if (createReq == null) {
            createReq = AdminExamCreateRequest.builder()
                    .examCode("VSAT_AUTO_" + System.currentTimeMillis() % 1000000)
                    .title("Đề thi tự động ma trận V-SAT")
                    .subjectId(1L)
                    .durationMinutes(90)
                    .difficulty(Difficulty.HARD)
                    .pricingType(ExamPricingType.FREE)
                    .price(BigDecimal.ZERO)
                    .build();
        }
        AdminExamResponse examRes = createExam(currentUserId, createReq);
        return generateByMatrixForExam(examRes.getId(), req);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"publicExams", "publicExamDetail", "publicExamBundle"}, allEntries = true)
    public MatrixGenerateResponse generateByMatrixForExam(Long examId, GenerateByMatrixRequest req) {
        Exam exam = loadExam(examId);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw invalidState("Cannot generate questions for exam in status " + exam.getStatus()
                    + ". Only DRAFT exams allow matrix generation.");
        }

        Map<QuestionType, Integer> targetCounts = new LinkedHashMap<>();
        List<BlueprintResponse.BlueprintCellResponse> blueprintCells = null;
        if (req != null && req.getBlueprintId() != null) {
            ExamBlueprint blueprint = examBlueprintRepository.findById(req.getBlueprintId())
                    .orElseThrow(() -> AppException.notFound("ExamBlueprint", req.getBlueprintId()));

            if (!blueprint.getSubjectId().equals(exam.getSubjectId())) {
                throw AppException.badRequest("Blueprint subject (" + blueprint.getSubjectId()
                        + ") does not match exam subject (" + exam.getSubjectId() + ")");
            }

            Map<QuestionType, Integer> bpCounts = new EnumMap<>(QuestionType.class);
            var cells = blueprint.getCellsJson();
            if (cells != null && !cells.isEmpty()) {
                for (var cell : cells) {
                    if (cell.getQuestionType() != null && cell.getQuestionCount() != null) {
                        QuestionType qt = cell.getQuestionType();
                        bpCounts.put(qt, bpCounts.getOrDefault(qt, 0) + cell.getQuestionCount());
                    }
                }
                blueprintCells = cells;
            } else if (blueprint.getTotalQuestions() != null && blueprint.getTotalQuestions() == VsatFormatRules.TOTAL_QUESTIONS) {
                bpCounts.putAll(VsatFormatRules.PART_COUNTS);
            }
            if (!VsatFormatRules.matchesVsatCounts(blueprint.getTotalQuestions(), bpCounts)) {
                throw AppException.badRequest("Blueprint does not match standard V-SAT structure (25 questions: 9 TF, 6 MCQ, 5 MATCH, 5 SA)");
            }
            exam.setBlueprintId(blueprint.getId());
            if (blueprint.getScoringProfileId() != null) {
                exam.setScoringProfileId(blueprint.getScoringProfileId());
            }
            targetCounts.putAll(VsatFormatRules.PART_COUNTS);
        } else {
            targetCounts.putAll(VsatFormatRules.PART_COUNTS);
        }

        List<Question> selectedQuestions = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Set<Long> usedQuestionIds = new HashSet<>();

        for (QuestionType type : VsatFormatRules.PARTS) {
            int needed = targetCounts.getOrDefault(type, 0);
            List<Question> candidates = questionRepository
                    .findBySubjectIdAndQuestionTypeAndStatusInOrderByIdAsc(
                            exam.getSubjectId(), type, VsatFormatRules.COMPOSABLE_STATUSES);

            List<Long> candidateIds = candidates.stream().map(Question::getId).filter(Objects::nonNull).toList();
            Map<Long, List<QuestionOption>> candidateOptions = batchOptionsByQuestionIds(candidateIds);

            List<Question> allValidForType = new ArrayList<>();
            for (Question cand : candidates) {
                List<QuestionOption> options = candidateOptions.getOrDefault(cand.getId(), Collections.emptyList());
                if (VsatFormatRules.validateQuestionStructure(cand, options).isEmpty()) {
                    allValidForType.add(cand);
                }
            }

            List<BlueprintResponse.BlueprintCellResponse> cellsForType = blueprintCells == null
                    ? List.of()
                    : blueprintCells.stream()
                            .filter(c -> c != null && c.getQuestionType() == type
                                    && c.getQuestionCount() != null && c.getQuestionCount() > 0)
                            .toList();

            List<Question> pickedForType = new ArrayList<>();
            if (!cellsForType.isEmpty()) {
                for (BlueprintResponse.BlueprintCellResponse cell : cellsForType) {
                    int cellNeed = cell.getQuestionCount();
                    int cellPicked = 0;

                    // Pass 1: exact match on topicId, cognitiveLevel, and difficulty (when present)
                    for (Question cand : allValidForType) {
                        if (cellPicked >= cellNeed) break;
                        if (usedQuestionIds.contains(cand.getId())) continue;
                        if (matchesBlueprintCell(cand, cell, true, true)) {
                            pickedForType.add(cand);
                            usedQuestionIds.add(cand.getId());
                            cellPicked++;
                        }
                    }

                    // Pass 2: relax cognitiveLevel & difficulty while honoring topicId
                    if (cellPicked < cellNeed && cell.getTopicId() != null) {
                        for (Question cand : allValidForType) {
                            if (cellPicked >= cellNeed) break;
                            if (usedQuestionIds.contains(cand.getId())) continue;
                            if (matchesBlueprintCell(cand, cell, true, false)) {
                                pickedForType.add(cand);
                                usedQuestionIds.add(cand.getId());
                                cellPicked++;
                            }
                        }
                    }

                    // Pass 3: fill remaining from same questionType pool
                    if (cellPicked < cellNeed) {
                        int beforeFallback = cellPicked;
                        for (Question cand : allValidForType) {
                            if (cellPicked >= cellNeed) break;
                            if (usedQuestionIds.contains(cand.getId())) continue;
                            pickedForType.add(cand);
                            usedQuestionIds.add(cand.getId());
                            cellPicked++;
                        }
                        if (cellPicked > beforeFallback) {
                            warnings.add("Ô ma trận " + type
                                    + (cell.getTopicId() != null ? " (topicId=" + cell.getTopicId() + ")" : "")
                                    + " thiếu câu khớp chính xác mức độ/chủ đề, đã bổ sung từ cùng dạng câu hỏi.");
                        }
                    }
                }
            } else {
                for (Question cand : allValidForType) {
                    if (pickedForType.size() >= needed) break;
                    if (usedQuestionIds.add(cand.getId())) {
                        pickedForType.add(cand);
                    }
                }
            }

            selectedQuestions.addAll(pickedForType);
            if (pickedForType.size() < needed) {
                warnings.add("Phần " + type + " chỉ có " + pickedForType.size() + "/" + needed + " câu đạt chuẩn.");
            }
        }

        // Clear persisted variants before deleting exam_questions so exam_variant_questions FK does not fail
        clearPersistedVariants(examId);

        List<ExamQuestion> existing =
                examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(examId);
        for (ExamQuestion eq : existing) {
            examQuestionRepository.deleteByExamIdAndQuestionId(examId, eq.getQuestionId());
        }

        int order = 1;
        BigDecimal totalRawScore = BigDecimal.ZERO;
        for (Question q : selectedQuestions) {
            BigDecimal points = VsatFormatRules.pointsFor(q.getQuestionType());
            totalRawScore = totalRawScore.add(points);
            examQuestionRepository.save(ExamQuestion.builder()
                    .examId(examId)
                    .questionId(q.getId())
                    .questionOrder(order++)
                    .maxRawScore(points)
                    .build());
        }

        syncQuestionCount(exam);
        examRepository.save(exam);

        // Variants were explicitly cleared above because exam composition changed; do not fabricate codes.
        List<String> variants = Collections.emptyList();

        return MatrixGenerateResponse.builder()
                .examId(examId)
                .examCode(exam.getExamCode())
                .selectedQuestions(selectedQuestions.size())
                .rawScore(totalRawScore)
                .variants(variants)
                .generationWarnings(warnings)
                .build();
    }

    // ---------- HELPERS ----------
    private boolean matchesBlueprintCell(
            Question candidate,
            BlueprintResponse.BlueprintCellResponse cell,
            boolean checkTopic,
            boolean checkCognitiveAndDifficulty
    ) {
        if (checkTopic && cell.getTopicId() != null && !cell.getTopicId().equals(candidate.getTopicId())) {
            return false;
        }
        if (checkCognitiveAndDifficulty) {
            if (cell.getCognitiveLevel() != null && cell.getCognitiveLevel() != candidate.getCognitiveLevel()) {
                return false;
            }
            if (cell.getDifficulty() != null && cell.getDifficulty() != candidate.getDifficulty()) {
                return false;
            }
        }
        return true;
    }

    private Long resolveRequestedScoringProfileId(Long requestedId, String requestedCode, Long subjectId) {
        if (requestedId != null) {
            if (!examRepository.existsScoringProfileById(requestedId)) {
                throw AppException.badRequest("Scoring profile không tồn tại: " + requestedId);
            }
            return requestedId;
        }
        if (requestedCode != null && !requestedCode.isBlank()) {
            String trimmed = requestedCode.trim();
            if (scoringProfileRepository != null) {
                return scoringProfileRepository.findByCode(trimmed)
                        .map(ScoringProfile::getId)
                        .orElseThrow(() -> AppException.badRequest("Scoring profile không tồn tại: " + trimmed));
            }
            Long foundId = examRepository.findScoringProfileIdByCode(trimmed);
            if (foundId == null) {
                throw AppException.badRequest("Scoring profile không tồn tại: " + trimmed);
            }
            return foundId;
        }
        return resolveScoringProfileIdForSubject(subjectId);
    }

    private void syncExamSections(Exam exam) {
        if (examSectionRepository == null) {
            return;
        }
        List<ExamQuestion> mappings =
                examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(exam.getId());
        if (mappings == null || mappings.isEmpty()) {
            return;
        }
        List<Long> questionIds = mappings.stream().map(ExamQuestion::getQuestionId).toList();
        Map<Long, Question> questionMap = questionRepository.findAllById(questionIds).stream()
                .collect(Collectors.toMap(Question::getId, q -> q, (a, b) -> a));

        Map<QuestionType, ExamSection> existingByType = new EnumMap<>(QuestionType.class);
        for (ExamSection sec : examSectionRepository.findByExamIdOrderBySectionOrderAsc(exam.getId())) {
            if (sec.getQuestionType() != null) {
                existingByType.put(sec.getQuestionType(), sec);
            }
        }

        for (int idx = 0; idx < VsatFormatRules.PARTS.size(); idx++) {
            QuestionType partType = VsatFormatRules.PARTS.get(idx);
            List<ExamQuestion> partMappings = mappings.stream()
                    .filter(eq -> {
                        Question q = questionMap.get(eq.getQuestionId());
                        return q != null && q.getQuestionType() == partType;
                    })
                    .toList();
            if (partMappings.isEmpty()) {
                continue;
            }
            BigDecimal partMaxScore = BigDecimal.ZERO;
            for (ExamQuestion eq : partMappings) {
                BigDecimal qScore = eq.getMaxRawScore() != null
                        ? eq.getMaxRawScore()
                        : VsatFormatRules.pointsFor(partType);
                if (eq.getMaxRawScore() == null) {
                    eq.setMaxRawScore(qScore);
                }
                partMaxScore = partMaxScore.add(qScore);
            }

            ExamSection section = existingByType.getOrDefault(partType, ExamSection.builder()
                    .examId(exam.getId())
                    .questionType(partType)
                    .build());
            section.setSectionOrder(idx + 1);
            section.setSectionTitle(sectionTitleFor(partType));
            section.setRequiredQuestionCount(partMappings.size());
            section.setMaxRawScore(partMaxScore);
            ExamSection savedSection = examSectionRepository.save(section);
            if (savedSection != null && savedSection.getId() != null) {
                for (ExamQuestion eq : partMappings) {
                    eq.setSectionId(savedSection.getId());
                }
            }
        }
        examQuestionRepository.saveAll(mappings);
    }

    private String sectionTitleFor(QuestionType type) {
        return switch (type) {
            case TRUE_FALSE -> "Phần I: Đúng / Sai";
            case SINGLE_CHOICE -> "Phần II: Trắc nghiệm 4 lựa chọn";
            case MATCHING -> "Phần III: Ghép hợp";
            case SHORT_ANSWER -> "Phần IV: Trả lời ngắn / Điền số";
            default -> type.name();
        };
    }

    private Long resolveScoringProfileIdForSubject(Long subjectId) {
        return examBlueprintRepository.findBySubjectId(subjectId).stream()
                .map(ExamBlueprint::getScoringProfileId)
                .filter(Objects::nonNull)
                .findFirst()
                .orElseGet(() -> examRepository.findScoringProfileIdByCode(VsatFormatRules.DEFAULT_SCORING_PROFILE_CODE));
    }

    private Exam loadExam(Long examId) {
        return examRepository.findById(examId)
                .orElseThrow(() -> AppException.notFound("Exam", examId));
    }

    private void validateExamCode(String examCode) {
        if (examCode == null || !EXAM_CODE_PATTERN.matcher(examCode).matches()) {
            throw AppException.validationFailed(
                    "examCode must match ^[A-Z][A-Z0-9_]{2,49}$");
        }
    }

    private BigDecimal validateAndNormalizePricing(ExamPricingType pricingType, BigDecimal price) {
        if (pricingType == null) {
            throw AppException.validationFailed("pricingType is required");
        }
        return switch (pricingType) {
            case FREE -> {
                if (price != null && price.compareTo(BigDecimal.ZERO) != 0) {
                    throw AppException.validationFailed(
                            "FREE exam requires price=0, got " + price.toPlainString());
                }
                yield BigDecimal.ZERO;
            }
            case PAID -> {
                if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
                    String msg = price == null ? "null" : price.toPlainString();
                    throw AppException.validationFailed(
                            "PAID exam requires price > 0, got " + msg);
                }
                if (price.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                    throw AppException.validationFailed(
                            "VND price must be an integer without decimals, got " + price.toPlainString());
                }
                yield price;
            }
            case PACKAGE -> {
                if (price != null && price.compareTo(BigDecimal.ZERO) < 0) {
                    throw AppException.validationFailed(
                            "PACKAGE exam requires price >= 0, got " + price.toPlainString());
                }
                if (price != null && price.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                    throw AppException.validationFailed(
                            "VND price must be an integer without decimals, got " + price.toPlainString());
                }
                yield price != null ? price : BigDecimal.ZERO;
            }
        };
    }

    private void validatePublishPricing(Exam exam) {
        validateAndNormalizePricing(exam.getPricingType(), exam.getPrice());
    }

    private Subject loadActiveSubject(Long subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> AppException.notFound("Subject", subjectId));
        if (!Boolean.TRUE.equals(subject.getIsActive())) {
            throw AppException.validationFailed(
                    "Subject " + subjectId + " is not active");
        }
        return subject;
    }

    private void validateComposableQuestion(Question question) {
        if (!isComposableQuestionStatus(question.getStatus())) {
            throw AppException.validationFailed(
                    "Question " + question.getId()
                            + " must be APPROVED or PUBLISHED before it can be added to an exam.");
        }
    }

    private void validatePublishReadiness(Exam exam) {
        long actualCount = examQuestionRepository.countByExamId(exam.getId());
        if (actualCount < 1) {
            throw invalidState("Cannot publish exam without at least one question.");
        }
        if (exam.getQuestionCount() == null || exam.getQuestionCount().longValue() != actualCount) {
            throw invalidState("Cannot publish exam because question_count="
                    + exam.getQuestionCount() + " but actual exam_questions count=" + actualCount);
        }

        List<ExamQuestion> mappings =
                examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(exam.getId());
        List<Long> questionIds = mappings.stream()
                .map(ExamQuestion::getQuestionId)
                .toList();
        List<Question> questions = questionRepository.findAllById(questionIds);
        if (questions.size() != questionIds.size()
                || questions.stream().anyMatch(q -> !isComposableQuestionStatus(q.getStatus()))) {
            throw AppException.validationFailed(
                    "All exam questions must be APPROVED or PUBLISHED before publish.");
        }

        validatePublishPricing(exam);

        Subject subject = subjectRepository.findById(exam.getSubjectId()).orElse(null);
        String subjectCode = subject != null ? subject.getCode() : null;

        boolean profileValid = exam.getScoringProfileId() != null
                && examRepository.existsScoringProfileById(exam.getScoringProfileId());

        Map<Long, Question> questionMap = questions.stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        Map<Long, List<QuestionOption>> optionsByQuestionId = batchOptionsByQuestionIds(questionIds);

        List<VsatFormatRules.ExamQuestionView> questionViews = new ArrayList<>();
        for (ExamQuestion eq : mappings) {
            Question q = questionMap.get(eq.getQuestionId());
            if (q != null) {
                List<QuestionOption> options = optionsByQuestionId.getOrDefault(q.getId(), Collections.emptyList());
                BigDecimal score = eq.getMaxRawScore() != null
                        ? eq.getMaxRawScore()
                        : VsatFormatRules.pointsFor(q.getQuestionType());
                questionViews.add(VsatFormatRules.ExamQuestionView.from(q, score, options));
            }
        }

        List<String> errors = VsatFormatRules.validateExam(
                exam.getSubjectId(),
                subjectCode,
                exam.getDurationMinutes(),
                profileValid,
                questionViews
        );

        if (!errors.isEmpty()) {
            throw AppException.validationFailed("V-SAT publish validation failed: " + String.join(", ", errors));
        }
    }

    private void validateReorderRequest(List<Long> requestedQuestionIds, List<ExamQuestion> currentMappings) {
        if (requestedQuestionIds == null || requestedQuestionIds.isEmpty()) {
            throw AppException.validationFailed("questionIds must contain the current exam questions in order.");
        }
        if (requestedQuestionIds.stream().anyMatch(id -> id == null)) {
            throw AppException.validationFailed("questionIds must not contain null values.");
        }

        Set<Long> requestedSet = new HashSet<>(requestedQuestionIds);
        if (requestedSet.size() != requestedQuestionIds.size()) {
            throw AppException.validationFailed("questionIds must not contain duplicate IDs.");
        }

        Set<Long> currentSet = new HashSet<>(
                currentMappings.stream().map(ExamQuestion::getQuestionId).toList());
        if (!requestedSet.equals(currentSet)) {
            throw AppException.validationFailed(
                    "questionIds must contain every current exam question exactly once, with no extras.");
        }
    }

    private void syncQuestionCount(Exam exam) {
        long count = examQuestionRepository.countByExamId(exam.getId());
        exam.setQuestionCount(Math.toIntExact(count));
    }

    private boolean isMetadataEditable(ExamStatus status) {
        return status == ExamStatus.DRAFT || status == ExamStatus.HIDDEN;
    }

    private boolean isComposableQuestionStatus(QuestionStatus status) {
        return status == QuestionStatus.APPROVED || status == QuestionStatus.PUBLISHED;
    }

    private void requireStatus(Exam exam, ExamStatus required, String action) {
        if (exam.getStatus() != required) {
            throw invalidState("Cannot " + action + " in status " + exam.getStatus()
                    + ". Only " + required + " exams allow this operation.");
        }
    }

    private void requireDraftCompositionState(Exam exam, String action) {
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw invalidState("Cannot " + action + " exam in status " + exam.getStatus()
                    + ". Only DRAFT exams allow question composition.");
        }
    }

    private AppException invalidState(String message) {
        return new AppException(HttpStatus.CONFLICT, "INVALID_STATE", message);
    }

    private Map<Long, Integer> batchQuestionCounts(List<Exam> exams) {
        if (exams == null || exams.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> examIds = exams.stream().map(Exam::getId).filter(Objects::nonNull).toList();
        if (examIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ExamQuestionRepository.ExamQuestionCount> rows = examQuestionRepository.countByExamIds(examIds);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        return rows.stream().collect(Collectors.toMap(
                ExamQuestionRepository.ExamQuestionCount::getExamId,
                row -> row.getCount() != null ? Math.toIntExact(row.getCount()) : 0,
                (a, b) -> a
        ));
    }

    private Map<Long, List<QuestionOption>> batchOptionsByQuestionIds(List<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, List<QuestionOption>> map = new HashMap<>();
        List<QuestionOption> fetched = questionOptionRepository
                .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(questionIds);
        if (fetched != null) {
            for (QuestionOption opt : fetched) {
                if (opt != null && opt.getQuestionId() != null) {
                    map.computeIfAbsent(opt.getQuestionId(), k -> new ArrayList<>()).add(opt);
                }
            }
        }
        return map;
    }

    private AdminExamSummaryResponse toSummaryResponse(Exam exam, Integer composedCount) {
        return AdminExamSummaryResponse.builder()
                .id(exam.getId())
                .examCode(exam.getExamCode())
                .title(exam.getTitle())
                .subjectId(exam.getSubjectId())
                .questionCount(composedCount)
                .durationMinutes(exam.getDurationMinutes())
                .difficulty(exam.getDifficulty())
                .pricingType(exam.getPricingType())
                .price(exam.getPrice())
                .status(exam.getStatus())
                .version(exam.getVersion())
                .lockVersion(exam.getLockVersion())
                .updatedAt(exam.getUpdatedAt())
                .build();
    }

    private AdminExamResponse toAdminResponse(Exam exam) {
        String subjectCode = subjectRepository.findById(exam.getSubjectId())
                .map(Subject::getCode)
                .orElse(null);
        Integer composedCount = Math.toIntExact(
                examQuestionRepository.countByExamId(exam.getId()));
        String scoringProfileCode = null;
        if (exam.getScoringProfileId() != null && scoringProfileRepository != null) {
            scoringProfileCode = scoringProfileRepository.findById(exam.getScoringProfileId())
                    .map(ScoringProfile::getCode)
                    .orElse(null);
        }
        return AdminExamResponse.builder()
                .id(exam.getId())
                .examCode(exam.getExamCode())
                .title(exam.getTitle())
                .subjectId(exam.getSubjectId())
                .subjectCode(subjectCode)
                .scoringProfileId(exam.getScoringProfileId())
                .scoringProfileCode(scoringProfileCode)
                .description(exam.getDescription())
                .questionCount(composedCount)
                .durationMinutes(exam.getDurationMinutes())
                .difficulty(exam.getDifficulty())
                .pricingType(exam.getPricingType())
                .price(exam.getPrice())
                .status(exam.getStatus())
                .tags(exam.getTags())
                .publishDate(exam.getPublishDate())
                .version(exam.getVersion())
                .lockVersion(exam.getLockVersion())
                .createdBy(exam.getCreatedBy())
                .reviewedBy(exam.getReviewedBy())
                .createdAt(exam.getCreatedAt())
                .updatedAt(exam.getUpdatedAt())
                .build();
    }
}
