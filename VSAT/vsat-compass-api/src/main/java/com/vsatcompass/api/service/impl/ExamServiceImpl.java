package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.response.ExamDetailResponse;
import com.vsatcompass.api.dto.response.ExamDownloadBundleResponse;
import com.vsatcompass.api.dto.response.QuestionGroupResponse;
import com.vsatcompass.api.dto.response.ExamSummaryResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.ExamWindow;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionGroup;
import com.vsatcompass.api.entity.QuestionMatchingChoice;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.ExamDeliveryMode;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.ExamService;
import com.vsatcompass.api.util.VsatFormatRules;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamServiceImpl implements ExamService {

    private final ExamRepository examRepository;
    private final ExamQuestionRepository examQuestionRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final QuestionGroupRepository questionGroupRepository;
    private final QuestionMatchingChoiceRepository questionMatchingChoiceRepository;
    private final ExamWindowRepository examWindowRepository;

    @Autowired(required = false)
    private EntitlementService entitlementService;

    @Autowired(required = false)
    @Lazy
    private ExamService selfProxy;

    @Override
    @Cacheable(value = "publicExams", key = "#pageable.pageNumber + '-' + #pageable.pageSize + '-' + #pageable.sort")
    public Page<ExamSummaryResponse> listPublishedFreeExams(Pageable pageable) {
        Page<Exam> page = examRepository.findByStatusAndPricingType(ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable);
        Map<Long, Integer> counts = batchQuestionCounts(page.getContent());
        return page.map(exam -> toSummaryResponse(exam, counts.getOrDefault(exam.getId(), 0), true));
    }

    @Override
    @Cacheable(value = "publicExams", key = "'all:' + #pageable.pageNumber + '-' + #pageable.pageSize + '-' + #pageable.sort")
    public Page<ExamSummaryResponse> listPublishedCatalogBase(Pageable pageable) {
        Page<Exam> page = examRepository.findByStatus(ExamStatus.PUBLISHED, pageable);
        Map<Long, Integer> counts = batchQuestionCounts(page.getContent());
        return page.map(exam -> toSummaryResponse(
                exam,
                counts.getOrDefault(exam.getId(), 0),
                exam.getPricingType() == null || exam.getPricingType() == ExamPricingType.FREE));
    }

    @Override
    public Page<ExamSummaryResponse> listPublishedExamsForUser(Pageable pageable, Long userId) {
        ExamService delegate = selfProxy != null ? selfProxy : this;
        Page<ExamSummaryResponse> basePage = delegate.listPublishedCatalogBase(pageable);
        if (userId == null || entitlementService == null || basePage.isEmpty()) {
            return basePage;
        }
        Set<Long> accessibleIds = entitlementService.getAccessibleExamIds(userId);
        List<ExamSummaryResponse> overlaid = basePage.getContent().stream()
                .map(item -> copySummaryWithAccess(item, computeHasAccess(item.getId(), item.getPricingType(), accessibleIds)))
                .toList();
        return new PageImpl<>(overlaid, basePage.getPageable(), basePage.getTotalElements());
    }

    @Override
    @Cacheable(value = "publicExamDetail", key = "#id")
    public ExamDetailResponse getPublicExam(Long id) {
        Exam exam = examRepository
                .findByIdAndStatusAndPricingType(id, ExamStatus.PUBLISHED, ExamPricingType.FREE)
                .orElseThrow(() -> AppException.notFound("Exam", id));
        return toDetailResponse(exam, computedQuestionCount(exam), true);
    }

    @Override
    @Cacheable(value = "publicExamDetail", key = "'all:' + #id")
    public ExamDetailResponse getPublishedDetailBase(Long id) {
        Exam exam = examRepository
                .findByIdAndStatus(id, ExamStatus.PUBLISHED)
                .orElseThrow(() -> AppException.notFound("Exam", id));
        boolean freeAccess = exam.getPricingType() == null || exam.getPricingType() == ExamPricingType.FREE;
        return toDetailResponse(exam, computedQuestionCount(exam), freeAccess);
    }

    @Override
    public ExamDetailResponse getPublicExamForUser(Long id, Long userId) {
        ExamService delegate = selfProxy != null ? selfProxy : this;
        ExamDetailResponse base = delegate.getPublishedDetailBase(id);
        if (userId == null || entitlementService == null
                || base.getPricingType() == null || base.getPricingType() == ExamPricingType.FREE) {
            return base;
        }
        Exam accessCheckStub = Exam.builder()
                .id(base.getId())
                .pricingType(base.getPricingType())
                .build();
        boolean hasAccess = entitlementService.hasExamAccess(userId, accessCheckStub);
        return copyDetailWithAccess(base, hasAccess);
    }

    @Override
    @Cacheable(value = "publicExamBundle", key = "#id")
    public ExamDownloadBundleResponse getDownloadBundle(Long id) {
        Exam exam = examRepository
                .findByIdAndStatusAndPricingType(id, ExamStatus.PUBLISHED, ExamPricingType.FREE)
                .filter(this::isZeroPrice)
                .orElseThrow(() -> AppException.notFound("Exam", id));
        assertDownloadAllowedByWindows(exam.getId());
        return buildDownloadBundle(exam);
    }

    @Override
    @Cacheable(value = "publicExamBundle", key = "'student:' + #id")
    public ExamDownloadBundleResponse getCachedDownloadBundleBase(Long id) {
        Exam exam = examRepository
                .findByIdAndStatus(id, ExamStatus.PUBLISHED)
                .orElseThrow(() -> AppException.notFound("Exam", id));
        return buildDownloadBundle(exam);
    }

    @Override
    public ExamDownloadBundleResponse getDownloadBundleForUser(Long id, Long userId) {
        Exam exam = examRepository
                .findByIdAndStatus(id, ExamStatus.PUBLISHED)
                .orElseThrow(() -> AppException.notFound("Exam", id));
        if (!computeHasAccess(exam, userId)) {
            throw AppException.forbidden("Đề thi yêu cầu mua quyền truy cập");
        }
        assertDownloadAllowedByWindows(exam.getId());
        ExamService delegate = selfProxy != null ? selfProxy : this;
        return delegate.getCachedDownloadBundleBase(id);
    }

    private void assertDownloadAllowedByWindows(Long examId) {
        List<ExamWindow> windows = examWindowRepository.findByExamIdOrderByCreatedAtDesc(examId);
        if (windows != null && !windows.isEmpty()) {
            OffsetDateTime now = OffsetDateTime.now();
            boolean hasActiveOrUpcomingRestrictedWindow = windows.stream()
                    .anyMatch(w -> w.getMode() == ExamDeliveryMode.SCHEDULED_MOCK
                            && !Boolean.TRUE.equals(w.getAllowOffline())
                            && (w.getEndAt() == null || now.isBefore(w.getEndAt())));
            if (hasActiveOrUpcomingRestrictedWindow) {
                throw AppException.forbidden(
                        "Đề thi thuộc ca thi tập trung không cho phép tải trước khi kết thúc ca thi");
            }
        }
    }

    private ExamDownloadBundleResponse buildDownloadBundle(Exam exam) {
        List<ExamQuestion> examQuestions = examQuestionRepository
                .findByExamIdOrderByQuestionOrderAscIdAsc(exam.getId());
        if (examQuestions == null || examQuestions.isEmpty()) {
            return ExamDownloadBundleResponse.builder()
                    .id(exam.getId())
                    .examCode(exam.getExamCode())
                    .title(exam.getTitle())
                    .subjectId(exam.getSubjectId())
                    .description(exam.getDescription())
                    .questionCount(0)
                    .durationMinutes(exam.getDurationMinutes())
                    .difficulty(exam.getDifficulty())
                    .pricingType(exam.getPricingType())
                    .tags(exam.getTags())
                    .publishDate(exam.getPublishDate())
                    .examVersion(exam.getVersion())
                    .updatedAt(exam.getUpdatedAt())
                    .questions(Collections.emptyList())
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

        List<Question> rawQuestions = new ArrayList<>(examQuestions.size());
        for (ExamQuestion eq : examQuestions) {
            Question q = questionMap.get(eq.getQuestionId());
            if (q == null) {
                throw AppException.notFound("Question", eq.getQuestionId());
            }
            rawQuestions.add(q);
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

        List<Long> matchingQuestionIds = rawQuestions.stream()
                .filter(q -> q.getQuestionType() == QuestionType.MATCHING)
                .map(Question::getId)
                .distinct()
                .toList();
        Map<Long, List<QuestionMatchingChoice>> matchingChoicesByQuestionId = new HashMap<>();
        if (!matchingQuestionIds.isEmpty() && questionMatchingChoiceRepository != null) {
            List<QuestionMatchingChoice> fetchedChoices = questionMatchingChoiceRepository
                    .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(matchingQuestionIds);
            if (fetchedChoices != null) {
                for (QuestionMatchingChoice choice : fetchedChoices) {
                    if (choice != null && choice.getQuestionId() != null) {
                        matchingChoicesByQuestionId
                                .computeIfAbsent(choice.getQuestionId(), k -> new ArrayList<>())
                                .add(choice);
                    }
                }
            }
        }

        Set<Long> groupIds = rawQuestions.stream()
                .map(Question::getQuestionGroupId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, QuestionGroupResponse> groupMap = groupIds.isEmpty()
                ? Collections.emptyMap()
                : questionGroupRepository.findAllById(groupIds).stream()
                        .collect(Collectors.toMap(QuestionGroup::getId, this::toQuestionGroupResponse));

        List<ExamDownloadBundleResponse.QuestionBundleItem> questions = new ArrayList<>(examQuestions.size());
        for (int i = 0; i < examQuestions.size(); i++) {
            Question q = rawQuestions.get(i);
            questions.add(toBundleQuestion(
                    examQuestions.get(i),
                    q,
                    optionsByQuestionId.getOrDefault(q.getId(), Collections.emptyList()),
                    matchingChoicesByQuestionId.getOrDefault(q.getId(), Collections.emptyList()),
                    groupMap));
        }

        return ExamDownloadBundleResponse.builder()
                .id(exam.getId())
                .examCode(exam.getExamCode())
                .title(exam.getTitle())
                .subjectId(exam.getSubjectId())
                .description(exam.getDescription())
                .questionCount(questions.size())
                .durationMinutes(exam.getDurationMinutes())
                .difficulty(exam.getDifficulty())
                .pricingType(exam.getPricingType())
                .tags(exam.getTags())
                .publishDate(exam.getPublishDate())
                .examVersion(exam.getVersion())
                .updatedAt(exam.getUpdatedAt())
                .questions(questions)
                .build();
    }

    private boolean computeHasAccess(Exam exam, Long userId) {
        if (exam.getPricingType() == null || exam.getPricingType() == ExamPricingType.FREE) {
            return true;
        }
        if (userId == null || entitlementService == null) {
            return false;
        }
        return entitlementService.hasExamAccess(userId, exam);
    }

    private boolean computeHasAccess(Long examId, ExamPricingType pricingType, Set<Long> accessibleIds) {
        if (pricingType == null || pricingType == ExamPricingType.FREE) {
            return true;
        }
        return accessibleIds != null && accessibleIds.contains(examId);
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

    private ExamSummaryResponse copySummaryWithAccess(ExamSummaryResponse src, boolean hasAccess) {
        return ExamSummaryResponse.builder()
                .id(src.getId())
                .examCode(src.getExamCode())
                .title(src.getTitle())
                .subjectId(src.getSubjectId())
                .description(src.getDescription())
                .questionCount(src.getQuestionCount())
                .durationMinutes(src.getDurationMinutes())
                .difficulty(src.getDifficulty())
                .pricingType(src.getPricingType())
                .price(src.getPrice())
                .hasAccess(hasAccess)
                .tags(src.getTags())
                .build();
    }

    private ExamDetailResponse copyDetailWithAccess(ExamDetailResponse src, boolean hasAccess) {
        return ExamDetailResponse.builder()
                .id(src.getId())
                .examCode(src.getExamCode())
                .title(src.getTitle())
                .subjectId(src.getSubjectId())
                .description(src.getDescription())
                .questionCount(src.getQuestionCount())
                .durationMinutes(src.getDurationMinutes())
                .difficulty(src.getDifficulty())
                .pricingType(src.getPricingType())
                .price(src.getPrice())
                .hasAccess(hasAccess)
                .tags(src.getTags())
                .publishDate(src.getPublishDate())
                .build();
    }

    private ExamSummaryResponse toSummaryResponse(Exam exam, Integer questionCount, boolean hasAccess) {
        return ExamSummaryResponse.builder()
                .id(exam.getId())
                .examCode(exam.getExamCode())
                .title(exam.getTitle())
                .subjectId(exam.getSubjectId())
                .description(exam.getDescription())
                .questionCount(questionCount)
                .durationMinutes(exam.getDurationMinutes())
                .difficulty(exam.getDifficulty())
                .pricingType(exam.getPricingType())
                .price(exam.getPrice())
                .hasAccess(hasAccess)
                .tags(exam.getTags())
                .build();
    }

    private ExamDetailResponse toDetailResponse(Exam exam, Integer questionCount, boolean hasAccess) {
        return ExamDetailResponse.builder()
                .id(exam.getId())
                .examCode(exam.getExamCode())
                .title(exam.getTitle())
                .subjectId(exam.getSubjectId())
                .description(exam.getDescription())
                .questionCount(questionCount)
                .durationMinutes(exam.getDurationMinutes())
                .difficulty(exam.getDifficulty())
                .pricingType(exam.getPricingType())
                .price(exam.getPrice())
                .hasAccess(hasAccess)
                .tags(exam.getTags())
                .publishDate(exam.getPublishDate())
                .build();
    }

    private Integer computedQuestionCount(Exam exam) {
        return Math.toIntExact(examQuestionRepository.countByExamId(exam.getId()));
    }


    private QuestionGroupResponse toQuestionGroupResponse(QuestionGroup g) {
        if (g == null) return null;
        boolean audioProtected = g.getAudioObjectKey() != null && !g.getAudioObjectKey().isBlank();
        return QuestionGroupResponse.builder()
                .id(g.getId())
                .code(g.getCode())
                .subjectId(g.getSubjectId())
                .title(g.getTitle())
                .passageText(g.getPassageText())
                .passageHtml(g.getPassageHtml())
                .imageUrl(g.getImageUrl())
                .audioUrl(audioProtected ? null : g.getAudioUrl())
                .audioObjectKey(null)
                .audioProtected(audioProtected)
                .audioDurationSec(g.getAudioDurationSec())
                .maxPlays(g.getMaxPlays() != null ? g.getMaxPlays() : 2)
                .build();
    }
    private ExamDownloadBundleResponse.QuestionBundleItem toBundleQuestion(
            ExamQuestion examQuestion,
            Question question,
            List<QuestionOption> options,
            List<QuestionMatchingChoice> preloadedMatchingChoices,
            Map<Long, QuestionGroupResponse> groupMap
    ) {
        QuestionType questionType = question.getQuestionType();
        BigDecimal maxRawScore = examQuestion.getMaxRawScore() != null
                ? examQuestion.getMaxRawScore()
                : VsatFormatRules.pointsFor(questionType);

        List<ExamDownloadBundleResponse.MatchingChoiceDto> matchingChoices = null;
        if (questionType == QuestionType.MATCHING) {
            matchingChoices = buildMatchingChoices(preloadedMatchingChoices, options);
        }

        QuestionGroupResponse group = question.getQuestionGroupId() != null
                ? groupMap.get(question.getQuestionGroupId())
                : null;
        return ExamDownloadBundleResponse.QuestionBundleItem.builder()
                .id(question.getId())
                .questionCode(question.getQuestionCode())
                .subjectId(question.getSubjectId())
                .topicId(question.getTopicId())
                .subtopicId(question.getSubtopicId())
                .questionGroupId(question.getQuestionGroupId())
                .questionGroup(group)
                .difficulty(question.getDifficulty())
                .questionType(questionType)
                .questionText(question.getQuestionText())
                .questionHtml(question.getQuestionHtml())
                .imageUrl(question.getImageUrl())
                .questionOrder(examQuestion.getQuestionOrder())
                .maxRawScore(maxRawScore)
                .options(options.stream().map(opt -> toBundleOption(opt, questionType)).toList())
                .matchingChoices(matchingChoices)
                .build();
    }

    private ExamDownloadBundleResponse.OptionBundleItem toBundleOption(
            QuestionOption option,
            QuestionType questionType
    ) {
        String optionText = VsatFormatRules.sanitizeOptionTextForStudent(option.getOptionText(), questionType);
        String optionHtml = VsatFormatRules.sanitizeOptionTextForStudent(option.getOptionHtml(), questionType);
        return ExamDownloadBundleResponse.OptionBundleItem.builder()
                .id(option.getId())
                .optionLabel(option.getOptionLabel())
                .optionText(optionText)
                .optionHtml(optionHtml)
                .imageUrl(option.getImageUrl())
                .displayOrder(option.getDisplayOrder())
                .build();
    }

    private List<ExamDownloadBundleResponse.MatchingChoiceDto> buildMatchingChoices(
            List<QuestionMatchingChoice> preloadedChoices,
            List<QuestionOption> options
    ) {
        if (preloadedChoices != null && !preloadedChoices.isEmpty()) {
            return preloadedChoices.stream()
                    .map(choice -> ExamDownloadBundleResponse.MatchingChoiceDto.builder()
                            .key(choice.getChoiceKey())
                            .text(choice.getChoiceText())
                            .build())
                    .toList();
        }
        Set<String> derivedKeys = new LinkedHashSet<>();
        for (QuestionOption option : options) {
            String target = VsatFormatRules.matchTarget(option.getOptionText());
            if (!target.isEmpty()) {
                derivedKeys.add(target);
            }
        }
        if (derivedKeys.isEmpty()) {
            return null;
        }
        return derivedKeys.stream()
                .sorted()
                .map(k -> ExamDownloadBundleResponse.MatchingChoiceDto.builder()
                        .key(k)
                        .text(k)
                        .build())
                .toList();
    }

    private boolean isZeroPrice(Exam exam) {
        return exam.getPrice() == null || BigDecimal.ZERO.compareTo(exam.getPrice()) == 0;
    }
}
