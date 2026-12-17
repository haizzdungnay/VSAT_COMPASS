package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.PracticeGradeRequest;
import com.vsatcompass.api.dto.response.PracticeGradeResponse;
import com.vsatcompass.api.dto.response.SessionQuestionContentResponse;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.service.impl.PracticeServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PracticeService - F2 adaptive practice")
class PracticeServiceTest {

    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock QuestionGroupRepository questionGroupRepository;
    @InjectMocks PracticeServiceImpl practiceService;

    @Test
    @DisplayName("getQuestions filters by subtopic and difficulty, strips answers")
    void getQuestions_filtersAndStripsAnswers() {
        Question question = question(1L, QuestionStatus.APPROVED, Difficulty.MEDIUM);
        when(questionRepository.findPracticeQuestions(eq(30L), eq(null), eq(Difficulty.MEDIUM), any(), eq(PageRequest.of(0, 5))))
                .thenReturn(List.of(question));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(List.of(1L)))
                .thenReturn(List.of(option(10L, false), option(11L, true)));

        List<SessionQuestionContentResponse> result = practiceService.getQuestions(30L, null, Difficulty.MEDIUM, 5);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getId()).isEqualTo(1L);
        assertThat(result.get(0).getOptions()).extracting("id").containsExactly(10L, 11L);
        assertThat(SessionQuestionContentResponse.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("correctAnswer", "explanation", "isCorrect");
        verify(questionRepository).findPracticeQuestions(eq(30L), eq(null), eq(Difficulty.MEDIUM), any(), eq(PageRequest.of(0, 5)));
    }

    @Test
    @DisplayName("grade returns correct with explanation for answered question")
    void grade_correct_returnsExplanation() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(1L, QuestionStatus.PUBLISHED, Difficulty.EASY)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(1L))
                .thenReturn(List.of(option(10L, false), option(11L, true)));

        PracticeGradeResponse result = practiceService.grade(new PracticeGradeRequest(1L, 11L));

        assertThat(result.isCorrect()).isTrue();
        assertThat(result.getCorrectOptionIds()).containsExactly(11L);
        assertThat(result.getExplanation()).isEqualTo("Because option 11 is correct");
    }

    @Test
    @DisplayName("grade returns wrong with correct option id")
    void grade_wrong_returnsCorrectOption() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(1L, QuestionStatus.PUBLISHED, Difficulty.EASY)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(1L))
                .thenReturn(List.of(option(10L, false), option(11L, true)));

        PracticeGradeResponse result = practiceService.grade(new PracticeGradeRequest(1L, 10L));

        assertThat(result.isCorrect()).isFalse();
        assertThat(result.getCorrectOptionIds()).containsExactly(11L);
    }

    @Test
    @DisplayName("grade rejects draft questions as not found")
    void grade_draftQuestion_rejected() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(1L, QuestionStatus.DRAFT, Difficulty.EASY)));

        assertThatThrownBy(() -> practiceService.grade(new PracticeGradeRequest(1L, 10L)))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    @DisplayName("getQuestions sanitizes MATCHING arrow targets and blanks SHORT_ANSWER option text")
    void getQuestions_sanitizesMatchingAndShortAnswerOptions() {
        Question matchingQ = Question.builder()
                .id(10L).questionCode("M1").subjectId(1L).topicId(2L).subtopicId(30L)
                .difficulty(Difficulty.MEDIUM).questionType(QuestionType.MATCHING)
                .questionText("Match").status(QuestionStatus.APPROVED).version(1).createdBy(1L).build();
        Question shortQ = Question.builder()
                .id(11L).questionCode("SA1").subjectId(1L).topicId(2L).subtopicId(30L)
                .difficulty(Difficulty.MEDIUM).questionType(QuestionType.SHORT_ANSWER)
                .questionText("Solve").status(QuestionStatus.APPROVED).version(1).createdBy(1L).build();

        when(questionRepository.findPracticeQuestions(eq(30L), eq(null), eq(Difficulty.MEDIUM), any(), eq(PageRequest.of(0, 5))))
                .thenReturn(List.of(matchingQ, shortQ));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(List.of(10L, 11L)))
                .thenReturn(List.of(
                        QuestionOption.builder().id(101L).questionId(10L).optionLabel("1")
                                .optionText("Mục 1 ⇄ C").displayOrder(1).build(),
                        QuestionOption.builder().id(102L).questionId(10L).optionLabel("2")
                                .optionText("Mục 2 -> A").displayOrder(2).build(),
                        QuestionOption.builder().id(111L).questionId(11L).optionLabel("A")
                                .optionText("12.5").isCorrect(true).displayOrder(1).build()
                ));

        List<SessionQuestionContentResponse> result = practiceService.getQuestions(30L, null, Difficulty.MEDIUM, 5);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getOptions()).extracting("content")
                .containsExactly("Mục 1", "Mục 2");
        assertThat(result.get(1).getOptions().get(0).getContent()).isNull();
    }

    @Test
    @DisplayName("SEC-4: grade(userId, request) blocks answer-oracle access for active/unreleased exam questions")
    void grade_lockedQuestion_throwsForbidden() {
        ExamSessionRepository sessionRepo = mock(ExamSessionRepository.class);
        ReflectionTestUtils.setField(practiceService, "examSessionRepository", sessionRepo);
        when(sessionRepo.isQuestionLockedForUser(55L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> practiceService.grade(55L, new PracticeGradeRequest(1L, 10L)))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verifyNoInteractions(questionRepository, questionOptionRepository);
    }

    @Test
    @DisplayName("P0-5: getQuestions(userId, ...) enforces user entitlement & exam lock filtering")
    void getQuestions_forUser_usesAccessibleFilterQuery() {
        Question freeQuestion = question(1L, QuestionStatus.PUBLISHED, Difficulty.MEDIUM);
        when(questionRepository.findAccessiblePracticeQuestionsForUser(
                eq(55L), eq(30L), eq(null), eq("MEDIUM"), any(), eq(10)))
                .thenReturn(List.of(freeQuestion));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(List.of(1L)))
                .thenReturn(List.of(option(10L, false), option(11L, true)));

        List<SessionQuestionContentResponse> result =
                practiceService.getQuestions(55L, 30L, null, Difficulty.MEDIUM, 10);

        assertThat(result).hasSize(1);
        verify(questionRepository).findAccessiblePracticeQuestionsForUser(
                eq(55L), eq(30L), eq(null), eq("MEDIUM"), eq(List.of("PUBLISHED")), eq(10));
    }

    @Test
    @DisplayName("P0-4: grade rejects APPROVED (unpublished) question so unpublished bank items never leak")
    void grade_approvedUnpublishedQuestion_rejected() {
        when(questionRepository.findById(2L)).thenReturn(Optional.of(question(2L, QuestionStatus.APPROVED, Difficulty.EASY)));

        assertThatThrownBy(() -> practiceService.grade(new PracticeGradeRequest(2L, 10L)))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private Question question(Long id, QuestionStatus status, Difficulty difficulty) {
        return Question.builder()
                .id(id)
                .questionCode("Q" + id)
                .subjectId(10L)
                .topicId(20L)
                .subtopicId(30L)
                .difficulty(difficulty)
                .questionType(QuestionType.SINGLE_CHOICE)
                .questionText("Question " + id)
                .explanation("Because option 11 is correct")
                .status(status)
                .version(1)
                .createdBy(99L)
                .build();
    }

    private QuestionOption option(Long id, boolean correct) {
        return QuestionOption.builder()
                .id(id)
                .questionId(1L)
                .optionLabel(id == 10L ? "A" : "B")
                .optionText("Option " + id)
                .isCorrect(correct)
                .displayOrder(id == 10L ? 1 : 2)
                .build();
    }
}
