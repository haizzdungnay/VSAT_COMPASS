package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.PracticeGradeRequest;
import com.vsatcompass.api.dto.response.PracticeGradeResponse;
import com.vsatcompass.api.dto.response.QuestionGroupResponse;
import com.vsatcompass.api.dto.response.QuestionOptionContentResponse;
import com.vsatcompass.api.dto.response.SessionQuestionContentResponse;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionGroup;
import com.vsatcompass.api.entity.QuestionMatchingChoice;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.service.PracticeService;
import com.vsatcompass.api.util.VsatFormatRules;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PracticeServiceImpl implements PracticeService {

    private static final List<QuestionStatus> VISIBLE_STATUSES = List.of(
            QuestionStatus.PUBLISHED
    );
    private static final List<String> VISIBLE_STATUS_NAMES = List.of(
            QuestionStatus.PUBLISHED.name()
    );

    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final QuestionGroupRepository questionGroupRepository;

    @Autowired(required = false)
    private ExamSessionRepository examSessionRepository;

    @Autowired(required = false)
    private QuestionMatchingChoiceRepository questionMatchingChoiceRepository;

    @Override
    @Transactional(readOnly = true)
    public List<SessionQuestionContentResponse> getQuestions(
            Long subtopicId,
            Long topicId,
            Difficulty difficulty,
            int limit
    ) {
        return getQuestions(null, subtopicId, topicId, difficulty, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SessionQuestionContentResponse> getQuestions(
            Long userId,
            Long subtopicId,
            Long topicId,
            Difficulty difficulty,
            int limit
    ) {
        Difficulty effectiveDifficulty = difficulty != null ? difficulty : Difficulty.MEDIUM;
        int boundedLimit = Math.max(1, Math.min(limit, 50));
        List<Question> questions = userId != null
                ? questionRepository.findAccessiblePracticeQuestionsForUser(
                        userId,
                        subtopicId,
                        topicId,
                        effectiveDifficulty.name(),
                        VISIBLE_STATUS_NAMES,
                        boundedLimit)
                : questionRepository.findPracticeQuestions(
                        subtopicId,
                        topicId,
                        effectiveDifficulty,
                        VISIBLE_STATUSES,
                        PageRequest.of(0, boundedLimit));
        if (questions == null || questions.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> questionIds = questions.stream()
                .map(Question::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, List<QuestionOption>> optionsByQuestionId = new HashMap<>();
        if (!questionIds.isEmpty()) {
            List<QuestionOption> fetchedOptions = questionOptionRepository
                    .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(questionIds);
            if (fetchedOptions != null) {
                for (QuestionOption opt : fetchedOptions) {
                    if (opt != null && opt.getQuestionId() != null) {
                        optionsByQuestionId.computeIfAbsent(opt.getQuestionId(), k -> new ArrayList<>()).add(opt);
                    }
                }
            }
        }

        List<Long> matchingQuestionIds = questions.stream()
                .filter(q -> q.getQuestionType() == QuestionType.MATCHING && q.getId() != null)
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

        Set<Long> groupIds = questions.stream()
                .map(Question::getQuestionGroupId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, QuestionGroupResponse> groupMap = groupIds.isEmpty()
                ? Collections.emptyMap()
                : questionGroupRepository.findAllById(groupIds).stream()
                        .collect(Collectors.toMap(QuestionGroup::getId, this::toQuestionGroupResponse, (a, b) -> a));

        return questions.stream()
                .map(q -> toQuestionContent(
                        q,
                        optionsByQuestionId.getOrDefault(q.getId(), Collections.emptyList()),
                        matchingChoicesByQuestionId.getOrDefault(q.getId(), Collections.emptyList()),
                        groupMap))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PracticeGradeResponse grade(PracticeGradeRequest request) {
        return grade(null, request);
    }

    @Override
    @Transactional(readOnly = true)
    public PracticeGradeResponse grade(Long userId, PracticeGradeRequest request) {
        if (userId != null && examSessionRepository != null
                && examSessionRepository.isQuestionLockedForUser(userId, request.getQuestionId())) {
            throw AppException.forbidden(
                    "Không thể chấm câu hỏi thuộc bài thi đang diễn ra hoặc chưa công bố đáp án");
        }

        Question question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> AppException.notFound("Question", request.getQuestionId()));
        if (!VISIBLE_STATUSES.contains(question.getStatus())) {
            throw AppException.notFound("Question", request.getQuestionId());
        }

        List<QuestionOption> options = questionOptionRepository
                .findByQuestionIdOrderByDisplayOrderAscIdAsc(question.getId());
        QuestionOption selected = options.stream()
                .filter(option -> Objects.equals(option.getId(), request.getSelectedOptionId()))
                .findFirst()
                .orElseThrow(() -> AppException.badRequest("Option khong thuoc cau hoi nay"));

        List<Long> correctOptionIds = options.stream()
                .filter(option -> Boolean.TRUE.equals(option.getIsCorrect()))
                .map(QuestionOption::getId)
                .toList();

        return PracticeGradeResponse.builder()
                .questionId(question.getId())
                .selectedOptionId(selected.getId())
                .correct(Boolean.TRUE.equals(selected.getIsCorrect()))
                .correctOptionIds(correctOptionIds)
                .explanation(question.getExplanation())
                .build();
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
    private SessionQuestionContentResponse toQuestionContent(
            Question question,
            List<QuestionOption> rawOptions,
            List<QuestionMatchingChoice> rawMatchingChoices,
            Map<Long, QuestionGroupResponse> groupMap
    ) {
        List<QuestionOptionContentResponse> options = rawOptions.stream()
                .map(option -> QuestionOptionContentResponse.builder()
                        .id(option.getId())
                        .optionLabel(option.getOptionLabel())
                        .content(VsatFormatRules.sanitizeOptionTextForStudent(
                                option.getOptionText(), question.getQuestionType()))
                        .imageUrl(option.getImageUrl())
                        .order(option.getDisplayOrder())
                        .build())
                .toList();

        List<SessionQuestionContentResponse.MatchingChoiceDto> matchingChoices = null;
        if (question.getQuestionType() == QuestionType.MATCHING
                && rawMatchingChoices != null && !rawMatchingChoices.isEmpty()) {
            matchingChoices = rawMatchingChoices.stream()
                    .map(choice -> SessionQuestionContentResponse.MatchingChoiceDto.builder()
                            .key(choice.getChoiceKey())
                            .text(choice.getChoiceText())
                            .build())
                    .toList();
        }

        QuestionGroupResponse group = question.getQuestionGroupId() != null
                ? groupMap.get(question.getQuestionGroupId())
                : null;
        return SessionQuestionContentResponse.builder()
                .id(question.getId())
                .questionCode(question.getQuestionCode())
                .questionGroupId(question.getQuestionGroupId())
                .questionGroup(group)
                .content(question.getQuestionText())
                .imageUrl(question.getImageUrl())
                .questionType(question.getQuestionType())
                .difficulty(question.getDifficulty())
                .order(0)
                .options(options)
                .matchingChoices(matchingChoices)
                .build();
    }
}
