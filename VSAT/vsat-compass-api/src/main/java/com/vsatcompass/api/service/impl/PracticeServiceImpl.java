package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.PracticeGradeRequest;
import com.vsatcompass.api.dto.response.PracticeGradeResponse;
import com.vsatcompass.api.dto.response.QuestionGroupResponse;
import com.vsatcompass.api.dto.response.QuestionOptionContentResponse;
import com.vsatcompass.api.dto.response.SessionQuestionContentResponse;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionGroup;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.service.PracticeService;
import com.vsatcompass.api.service.media.MediaStorageService;
import com.vsatcompass.api.util.VsatFormatRules;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PracticeServiceImpl implements PracticeService {

    private static final List<QuestionStatus> VISIBLE_STATUSES = List.of(
            QuestionStatus.APPROVED,
            QuestionStatus.PUBLISHED
    );
    private static final List<String> VISIBLE_STATUS_NAMES = List.of(
            QuestionStatus.APPROVED.name(),
            QuestionStatus.PUBLISHED.name()
    );

    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final QuestionGroupRepository questionGroupRepository;

    @Autowired(required = false)
    private ExamSessionRepository examSessionRepository;

    @Autowired(required = false)
    private MediaStorageService mediaStorageService;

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
        return questions.stream()
                .map(this::toQuestionContent)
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
        String audioUrl = g.getAudioUrl();
        if (audioProtected) {
            audioUrl = mediaStorageService != null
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
    private SessionQuestionContentResponse toQuestionContent(Question question) {
        List<QuestionOptionContentResponse> options = questionOptionRepository
                .findByQuestionIdOrderByDisplayOrderAscIdAsc(question.getId())
                .stream()
                .map(option -> QuestionOptionContentResponse.builder()
                        .id(option.getId())
                        .optionLabel(option.getOptionLabel())
                        .content(VsatFormatRules.sanitizeOptionTextForStudent(
                                option.getOptionText(), question.getQuestionType()))
                        .order(option.getDisplayOrder())
                        .build())
                .toList();

        QuestionGroupResponse group = null;
        if (question.getQuestionGroupId() != null) {
            group = questionGroupRepository.findById(question.getQuestionGroupId())
                    .map(this::toQuestionGroupResponse)
                    .orElse(null);
        }
        return SessionQuestionContentResponse.builder()
                .id(question.getId())
                .questionCode(question.getQuestionCode())
                .questionGroupId(question.getQuestionGroupId())
                .questionGroup(group)
                .content(question.getQuestionText())
                .questionType(question.getQuestionType())
                .difficulty(question.getDifficulty())
                .order(0)
                .options(options)
                .build();
    }
}
