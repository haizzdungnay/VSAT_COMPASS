package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.SessionRequest;
import com.vsatcompass.api.dto.response.AudioPlayResponse;
import com.vsatcompass.api.dto.response.QuestionAnswerKeyResponse;
import com.vsatcompass.api.dto.response.QuestionOptionContentResponse;
import com.vsatcompass.api.dto.response.SessionAnswerKeysResponse;
import com.vsatcompass.api.dto.response.SessionAnswerResponse;
import com.vsatcompass.api.dto.response.SessionQuestionContentResponse;
import com.vsatcompass.api.dto.response.SessionResponse;
import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.ExamSession;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionGroup;
import com.vsatcompass.api.entity.QuestionMatchingChoice;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.entity.enums.SessionMode;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.SessionAnswerRepository;
import com.vsatcompass.api.entity.SessionAnswer;
import com.vsatcompass.api.service.impl.SessionServiceImpl;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/*
 * Trust boundary note: SessionService.clientSubmit NEVER trusts client-supplied
 * score/correctCount. It recomputes scores server-side from submitted answers
 * (selectedOptionId + answerPayload) using V-SAT 2026 rules.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("SessionService — characterization tests (Spring Boot 3.2.5 baseline)")
class SessionServiceTest {

    @Mock ExamSessionRepository examSessionRepository;
    @Mock ExamQuestionRepository examQuestionRepository;
    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock SessionAnswerRepository sessionAnswerRepository;
    @Mock QuestionGroupRepository questionGroupRepository;
    @Mock QuestionMatchingChoiceRepository questionMatchingChoiceRepository;
    @Mock ExamWindowRepository examWindowRepository;

    @InjectMocks SessionServiceImpl sessionService;

    private static final Long USER_ID = 7L;
    private static final Long OTHER_USER_ID = 99L;
    private static final Long EXAM_ID = 100L;
    private static final Long SESSION_ID = 555L;
    private static final Long QUESTION_ID = 200L;
    private static final Long SECOND_QUESTION_ID = 201L;

    private ExamSession inProgressSession;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(sessionService, "questionMatchingChoiceRepository", questionMatchingChoiceRepository);
        inProgressSession = ExamSession.builder()
                .id(SESSION_ID)
                .userId(USER_ID)
                .examId(EXAM_ID)
                .mode(SessionMode.MOCK_EXAM)
                .status(SessionStatus.IN_PROGRESS)
                .totalQuestions(50)
                .answeredCount(0)
                .correctCount(0)
                .wrongCount(0)
                .skippedCount(0)
                .deviceType("ANDROID")
                .build();
    }

    private SessionRequest.StartSession startReq(Long examId, String mode, Integer totalQuestions) {
        SessionRequest.StartSession r = new SessionRequest.StartSession();
        r.setExamId(examId);
        r.setMode(mode);
        r.setTotalQuestions(totalQuestions);
        return r;
    }

    private SessionRequest.ClientSubmit submitReq(double score, int correctCount, int totalQuestions, int timeSpent) {
        SessionRequest.ClientSubmit r = new SessionRequest.ClientSubmit();
        r.setScore(score);
        r.setCorrectCount(correctCount);
        r.setTotalQuestions(totalQuestions);
        r.setTimeSpentSeconds(timeSpent);
        return r;
    }

    private void mockStartSessionSave() {
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> {
            ExamSession s = inv.getArgument(0);
            s.setId(SESSION_ID);
            return s;
        });
    }

    private void mockOrderedExamQuestions(List<ExamQuestion> questions) {
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(questions);
    }

    // ===== startSession =====

    @Test
    @DisplayName("startSession: happy path persists IN_PROGRESS session with given mode")
    void startSession_happyPath_persistsSession() {
        mockStartSessionSave();
        mockOrderedExamQuestions(Collections.emptyList());

        SessionResponse.SessionInfo info = sessionService.startSession(
                USER_ID, startReq(EXAM_ID, "PRACTICE", 30));

        assertThat(info.getId()).isEqualTo(SESSION_ID);
        assertThat(info.getExamId()).isEqualTo(EXAM_ID);
        assertThat(info.getMode()).isEqualTo("PRACTICE");
        assertThat(info.getStatus()).isEqualTo("IN_PROGRESS");

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        ExamSession saved = cap.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getMode()).isEqualTo(SessionMode.PRACTICE);
        assertThat(saved.getStatus()).isEqualTo(SessionStatus.IN_PROGRESS);
        assertThat(saved.getTotalQuestions()).isEqualTo(30);
        assertThat(saved.getDeviceType()).isEqualTo("ANDROID");
    }

    @Test
    @DisplayName("startSession: response includes orderedQuestionIds")
    void startSession_happyPath_returns_orderedQuestionIds() {
        mockStartSessionSave();
        mockOrderedExamQuestions(List.of(
                examQuestion(QUESTION_ID, 1),
                examQuestion(SECOND_QUESTION_ID, 2)
        ));

        SessionResponse.SessionInfo info = sessionService.startSession(
                USER_ID, startReq(EXAM_ID, "MOCK_EXAM", 2));

        assertThat(info.getOrderedQuestionIds())
                .containsExactly(QUESTION_ID, SECOND_QUESTION_ID);
    }

    @Test
    @DisplayName("startSession: empty exam returns empty orderedQuestionIds")
    void startSession_examHasNoQuestions_returns_emptyOrderedQuestionIds() {
        mockStartSessionSave();
        mockOrderedExamQuestions(Collections.emptyList());

        SessionResponse.SessionInfo info = sessionService.startSession(
                USER_ID, startReq(EXAM_ID, "MOCK_EXAM", 30));

        assertThat(info.getOrderedQuestionIds()).isNotNull();
        assertThat(info.getOrderedQuestionIds()).isEmpty();
    }

    @Test
    @DisplayName("startSession: orderedQuestionIds follow repository question order")
    void startSession_orderedQuestionIds_followQuestionOrder() {
        mockStartSessionSave();
        mockOrderedExamQuestions(List.of(
                examQuestion(SECOND_QUESTION_ID, 1),
                examQuestion(QUESTION_ID, 2)
        ));

        SessionResponse.SessionInfo info = sessionService.startSession(
                USER_ID, startReq(EXAM_ID, "PRACTICE", 2));

        assertThat(info.getOrderedQuestionIds())
                .containsExactly(SECOND_QUESTION_ID, QUESTION_ID);
    }

    @Test
    @DisplayName("startSession: invalid mode string throws BAD_REQUEST and does not save")
    void startSession_invalidMode_throwsBadRequest() {
        assertThatThrownBy(() -> sessionService.startSession(
                USER_ID, startReq(EXAM_ID, "NOT_A_MODE", 50)))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("startSession: null mode defaults to MOCK_EXAM")
    void startSession_modeNull_defaultsToMockExam() {
        mockStartSessionSave();
        mockOrderedExamQuestions(Collections.emptyList());

        SessionResponse.SessionInfo info = sessionService.startSession(
                USER_ID, startReq(EXAM_ID, null, 30));

        assertThat(info.getMode()).isEqualTo("MOCK_EXAM");

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        assertThat(cap.getValue().getMode()).isEqualTo(SessionMode.MOCK_EXAM);
    }

    @Test
    @DisplayName("startSession: SCHEDULED_MOCK alias maps to MOCK_EXAM")
    void startSession_scheduledMockMode_mapsToMockExam() {
        mockStartSessionSave();
        mockOrderedExamQuestions(Collections.emptyList());

        SessionResponse.SessionInfo info = sessionService.startSession(
                USER_ID, startReq(EXAM_ID, "SCHEDULED_MOCK", 30));

        assertThat(info.getMode()).isEqualTo("MOCK_EXAM");

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        assertThat(cap.getValue().getMode()).isEqualTo(SessionMode.MOCK_EXAM);
    }

    @Test
    @DisplayName("startSession: null totalQuestions defaults to 0 (client populates via client-submit)")
    void startSession_totalQuestionsNull_defaultsToZero() {
        mockStartSessionSave();
        mockOrderedExamQuestions(Collections.emptyList());

        SessionResponse.SessionInfo info = sessionService.startSession(
                USER_ID, startReq(EXAM_ID, "MOCK_EXAM", null));

        assertThat(info.getTotalQuestions()).isEqualTo(0);

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        assertThat(cap.getValue().getTotalQuestions()).isEqualTo(0);
    }

    // ===== clientSubmit =====

    @Test
    @DisplayName("clientSubmit: ignores forged client score and recomputes V-SAT 2026 scores server-side")
    void clientSubmit_happyPath_recomputesScoreServerSide() {
        inProgressSession.setStartedAt(OffsetDateTime.now().minusSeconds(1800));
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(
                        examQuestion(QUESTION_ID, 1),
                        examQuestion(SECOND_QUESTION_ID, 2)
                ));

        Question mcq = Question.builder().id(QUESTION_ID).questionCode("MCQ-1").questionType(QuestionType.SINGLE_CHOICE).build();
        Question tf = Question.builder().id(SECOND_QUESTION_ID).questionCode("TF-1").questionType(QuestionType.TRUE_FALSE).build();
        when(questionRepository.findAllById(anyCollection())).thenReturn(List.of(mcq, tf));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(anyCollection()))
                .thenReturn(List.of(
                        option(301L, QUESTION_ID, true, 1),
                        option(302L, QUESTION_ID, false, 2),
                        QuestionOption.builder().id(401L).questionId(SECOND_QUESTION_ID).optionLabel("a").isCorrect(true).displayOrder(1).build(),
                        QuestionOption.builder().id(402L).questionId(SECOND_QUESTION_ID).optionLabel("b").isCorrect(false).displayOrder(2).build(),
                        QuestionOption.builder().id(403L).questionId(SECOND_QUESTION_ID).optionLabel("c").isCorrect(true).displayOrder(3).build(),
                        QuestionOption.builder().id(404L).questionId(SECOND_QUESTION_ID).optionLabel("d").isCorrect(false).displayOrder(4).build()
                ));

        SessionRequest.ClientSubmit request = submitReq(100.0, 2, 2, 1800);
        SessionRequest.ClientSubmit.ClientSubmitAnswer a1 = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        a1.setQuestionId(QUESTION_ID);
        a1.setSelectedOptionId(302L); // wrong -> 0 pts
        SessionRequest.ClientSubmit.ClientSubmitAnswer a2 = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        a2.setQuestionId(SECOND_QUESTION_ID);
        a2.setAnswerPayload(Map.of("a", true, "b", false, "c", true, "d", true)); // 3/4 -> 3.0 pts, isCorrect=false
        request.setAnswers(List.of(a1, a2));

        SessionResponse.SessionInfo info = sessionService.clientSubmit(USER_ID, SESSION_ID, request);

        assertThat(info.getStatus()).isEqualTo("SUBMITTED");
        assertThat(info.getRawScore()).isEqualByComparingTo(new BigDecimal("3.0"));
        assertThat(info.getMaxRawScore()).isEqualByComparingTo(new BigDecimal("12.00"));
        assertThat(info.getScore()).isEqualByComparingTo(new BigDecimal("25.00"));
        assertThat(info.getCorrectCount()).isEqualTo(0);
        assertThat(info.getTotalQuestions()).isEqualTo(2);
        assertThat(info.getOrderedQuestionIds()).containsExactly(QUESTION_ID, SECOND_QUESTION_ID);
        assertThat(info.getTimeSpentSeconds()).isBetween(1800, 1805);

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        ExamSession saved = cap.getValue();
        assertThat(saved.getStatus()).isEqualTo(SessionStatus.SUBMITTED);
        assertThat(saved.getSubmittedAt()).isNotNull();
        assertThat(saved.getScore()).isEqualByComparingTo(new BigDecimal("25.00"));
        assertThat(saved.getRawScore()).isEqualByComparingTo(new BigDecimal("3.0"));
        assertThat(saved.getCorrectCount()).isEqualTo(0);
        assertThat(saved.getWrongCount()).isEqualTo(2);
        assertThat(saved.getAnsweredCount()).isEqualTo(2);
        assertThat(saved.getSkippedCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("clientSubmit: persists session answers and computes MATCHING + SHORT_ANSWER payloads even when client score is null")
    void clientSubmit_withAnswers_persistsSessionAnswers() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(
                        examQuestion(QUESTION_ID, 1),
                        examQuestion(SECOND_QUESTION_ID, 2)
                ));
        when(questionRepository.findAllById(anyCollection()))
                .thenReturn(List.of(
                        Question.builder().id(QUESTION_ID).questionType(QuestionType.MATCHING).build(),
                        Question.builder().id(SECOND_QUESTION_ID).questionType(QuestionType.SHORT_ANSWER).build()
                ));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(anyCollection()))
                .thenReturn(List.of(
                        QuestionOption.builder().id(301L).questionId(QUESTION_ID).optionLabel("1").optionText("P1 ⇄ A").isCorrect(true).displayOrder(1).build(),
                        QuestionOption.builder().id(302L).questionId(QUESTION_ID).optionLabel("2").optionText("P2 ⇄ B").isCorrect(true).displayOrder(2).build(),
                        QuestionOption.builder().id(401L).questionId(SECOND_QUESTION_ID).optionLabel("Đáp án").optionText("12.5").isCorrect(true).displayOrder(1).build()
                ));

        SessionRequest.ClientSubmit request = new SessionRequest.ClientSubmit();
        request.setTotalQuestions(2);
        request.setTimeSpentSeconds(120);
        SessionRequest.ClientSubmit.ClientSubmitAnswer a1 = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        a1.setQuestionId(QUESTION_ID);
        a1.setAnswerPayload(Map.of("1", "A", "2", "B")); // 2*1.5 = 3.0 pts, isCorrect=true
        SessionRequest.ClientSubmit.ClientSubmitAnswer a2 = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        a2.setQuestionId(SECOND_QUESTION_ID);
        a2.setAnswerPayload(Map.of("value", "12.50")); // 6.0 pts, isCorrect=true
        request.setAnswers(List.of(a1, a2));

        SessionResponse.SessionInfo info = sessionService.clientSubmit(USER_ID, SESSION_ID, request);

        assertThat(info.getCorrectCount()).isEqualTo(2);
        assertThat(info.getRawScore()).isEqualByComparingTo(new BigDecimal("9.0"));
        assertThat(info.getScore()).isEqualByComparingTo(new BigDecimal("75.00"));

        verify(sessionAnswerRepository).deleteBySessionId(SESSION_ID);
        ArgumentCaptor<List<SessionAnswer>> answersCaptor = ArgumentCaptor.forClass(List.class);
        verify(sessionAnswerRepository).saveAll(answersCaptor.capture());
        assertThat(answersCaptor.getValue()).hasSize(2);
        assertThat(answersCaptor.getValue()).allSatisfy(row -> assertThat(row.getIsCorrect()).isTrue());
    }

    @Test
    @DisplayName("clientSubmit: all correct answers sets zero-wrong and 100% score (boundary)")
    void clientSubmit_correctEqualsTotal_persistsAllAnsweredZeroWrong() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findAllById(anyCollection()))
                .thenReturn(List.of(Question.builder().id(QUESTION_ID).questionType(QuestionType.SINGLE_CHOICE).build()));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(anyCollection()))
                .thenReturn(List.of(option(301L, QUESTION_ID, true, 1)));

        SessionRequest.ClientSubmit request = submitReq(10.0, 0, 1, 1800);
        SessionRequest.ClientSubmit.ClientSubmitAnswer answer = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        answer.setQuestionId(QUESTION_ID);
        answer.setSelectedOptionId(301L);
        request.setAnswers(List.of(answer));

        SessionResponse.SessionInfo info = sessionService.clientSubmit(USER_ID, SESSION_ID, request);

        assertThat(info.getStatus()).isEqualTo("SUBMITTED");
        assertThat(info.getCorrectCount()).isEqualTo(1);
        assertThat(info.getTotalQuestions()).isEqualTo(1);
        assertThat(info.getScore()).isEqualByComparingTo(new BigDecimal("100.00"));

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        ExamSession saved = cap.getValue();
        assertThat(saved.getStatus()).isEqualTo(SessionStatus.SUBMITTED);
        assertThat(saved.getCorrectCount()).isEqualTo(1);
        assertThat(saved.getTotalQuestions()).isEqualTo(1);
        assertThat(saved.getWrongCount()).isEqualTo(0);
        assertThat(saved.getAnsweredCount()).isEqualTo(1);
        assertThat(saved.getSkippedCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("clientSubmit: unknown sessionId throws RESOURCE_NOT_FOUND with 404")
    void clientSubmit_unknownSessionId_throwsNotFound() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sessionService.clientSubmit(
                USER_ID, SESSION_ID, submitReq(80.0, 40, 50, 1800)))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("clientSubmit: session belongs to a different user throws SESSION_FORBIDDEN with 403")
    void clientSubmit_differentUser_throwsForbidden() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.clientSubmit(
                OTHER_USER_ID, SESSION_ID, submitReq(80.0, 40, 50, 1800)))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("SESSION_FORBIDDEN");
                });

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("clientSubmit: already SUBMITTED session throws SESSION_ALREADY_SUBMITTED with 409 (anti-replay)")
    void clientSubmit_alreadySubmitted_throwsConflict() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.clientSubmit(
                USER_ID, SESSION_ID, submitReq(80.0, 40, 50, 1800)))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SESSION_ALREADY_SUBMITTED");
                });

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("clientSubmit: session in non-IN_PROGRESS terminal state (e.g. ABANDONED) throws BAD_REQUEST")
    void clientSubmit_abandonedSession_throwsBadRequest() {
        inProgressSession.setStatus(SessionStatus.ABANDONED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.clientSubmit(
                USER_ID, SESSION_ID, submitReq(80.0, 40, 50, 1800)))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("clientSubmit: session in TIMED_OUT terminal state throws BAD_REQUEST")
    void clientSubmit_timedOutSession_throwsBadRequest() {
        inProgressSession.setStatus(SessionStatus.TIMED_OUT);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.clientSubmit(
                USER_ID, SESSION_ID, submitReq(80.0, 40, 50, 1800)))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("clientSubmit: question not belonging to session exam throws BAD_REQUEST")
    void clientSubmit_questionOutOfExam_throwsBadRequest() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));

        SessionRequest.ClientSubmit request = submitReq(100.0, 1, 1, 1800);
        SessionRequest.ClientSubmit.ClientSubmitAnswer answer = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        answer.setQuestionId(9999L);
        answer.setSelectedOptionId(301L);
        request.setAnswers(List.of(answer));

        assertThatThrownBy(() -> sessionService.clientSubmit(USER_ID, SESSION_ID, request))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(examSessionRepository, never()).save(any());
    }

    // ===== getQuestionForSession =====

    @Test
    @DisplayName("getQuestionForSession: happy path returns content and options without answer keys")
    void getQuestionForSession_happyPath_returnsQuestionContent() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 3)));
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(question(QUESTION_ID, "Hidden explanation")));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(
                        option(301L, QUESTION_ID, true, 1),
                        option(302L, QUESTION_ID, false, 2)
                ));

        SessionQuestionContentResponse response =
                sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID);

        assertThat(response.getId()).isEqualTo(QUESTION_ID);
        assertThat(response.getQuestionCode()).isEqualTo("Q-200");
        assertThat(response.getContent()).isEqualTo("Question text 200");
        assertThat(response.getQuestionType()).isEqualTo(QuestionType.SINGLE_CHOICE);
        assertThat(response.getDifficulty()).isEqualTo(Difficulty.MEDIUM);
        assertThat(response.getOrder()).isEqualTo(3);
        assertThat(response.getOptions()).hasSize(2);
        assertThat(response.getOptions().get(0).getId()).isEqualTo(301L);
        assertThat(response.getOptions().get(0).getContent()).isEqualTo("Option 1");
        assertThat(response.getOptions().get(0).getOrder()).isEqualTo(1);
    }

    @Test
    @DisplayName("getQuestionForSession: unknown session throws RESOURCE_NOT_FOUND with 404")
    void getQuestionForSession_unknownSession_throwsNotFound() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });

        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(any());
    }

    @Test
    @DisplayName("getQuestionForSession: different user throws SESSION_FORBIDDEN with 403")
    void getQuestionForSession_differentUser_throwsForbidden() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, OTHER_USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("SESSION_FORBIDDEN");
                });

        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(any());
    }

    @Test
    @DisplayName("getQuestionForSession: SUBMITTED session is allowed")
    void getQuestionForSession_submittedSession_allowed() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findById(QUESTION_ID))
                .thenReturn(Optional.of(question(QUESTION_ID, "Exp")));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(option(301L, QUESTION_ID, true, 1)));

        SessionQuestionContentResponse res = sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID);
        assertThat(res).isNotNull();
        assertThat(res.getId()).isEqualTo(QUESTION_ID);
    }

    @Test
    @DisplayName("getQuestionForSession: TIMED_OUT session returns question content")
    void getQuestionForSession_timedOutSession_returnsContent() {
        inProgressSession.setStatus(SessionStatus.TIMED_OUT);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findById(QUESTION_ID))
                .thenReturn(Optional.of(question(QUESTION_ID, "Explanation")));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(option(301L, QUESTION_ID, true, 1)));

        SessionQuestionContentResponse res = sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID);
        assertThat(res).isNotNull();
        assertThat(res.getId()).isEqualTo(QUESTION_ID);
    }

    @Test
    @DisplayName("getQuestionForSession: ABANDONED session throws BAD_REQUEST")
    void getQuestionForSession_abandonedSession_throwsBadRequest() {
        assertQuestionContentStatusRejected(SessionStatus.ABANDONED);
    }

    @Test
    @DisplayName("getQuestionForSession: question outside session exam throws RESOURCE_NOT_FOUND")
    void getQuestionForSession_questionNotInExam_throwsNotFound() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });

        verify(questionRepository, never()).findById(any());
        verify(questionOptionRepository, never()).findByQuestionIdOrderByDisplayOrderAscIdAsc(any());
    }

    @Test
    @DisplayName("getQuestionForSession DTOs do not expose answer key or explanation fields")
    void getQuestionForSession_contentDtos_doNotExposeAnswerKeys() {
        assertThat(Arrays.stream(SessionQuestionContentResponse.class.getDeclaredFields())
                .map(field -> field.getName()))
                .doesNotContain("isCorrect", "correctAnswer", "explanation");
        assertThat(Arrays.stream(QuestionOptionContentResponse.class.getDeclaredFields())
                .map(field -> field.getName()))
                .doesNotContain("isCorrect", "correctAnswer", "explanation");
    }

    // ===== getAnswerKeysForSession =====

    @Test
    @DisplayName("getAnswerKeysForSession: happy path returns correct option ids and explanations")
    void getAnswerKeysForSession_happyPath_returnsKeys() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(
                        examQuestion(QUESTION_ID, 1),
                        examQuestion(SECOND_QUESTION_ID, 2)
                ));
        when(questionRepository.findAllById(List.of(QUESTION_ID, SECOND_QUESTION_ID)))
                .thenReturn(List.of(
                        question(QUESTION_ID, "Because A"),
                        question(SECOND_QUESTION_ID, "Because B and C")
                ));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(
                List.of(QUESTION_ID, SECOND_QUESTION_ID)))
                .thenReturn(List.of(
                        option(301L, QUESTION_ID, true, 1),
                        option(302L, QUESTION_ID, false, 2),
                        option(401L, SECOND_QUESTION_ID, true, 1),
                        option(402L, SECOND_QUESTION_ID, true, 2),
                        option(403L, SECOND_QUESTION_ID, false, 3)
                ));

        SessionAnswerKeysResponse response =
                sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID);

        assertThat(response.getSessionId()).isEqualTo(SESSION_ID);
        assertThat(response.getExamId()).isEqualTo(EXAM_ID);
        assertThat(response.getQuestions()).hasSize(2);
        assertThat(response.getQuestions().get(0).getQuestionId()).isEqualTo(QUESTION_ID);
        assertThat(response.getQuestions().get(0).getCorrectOptionIds()).containsExactly(301L);
        assertThat(response.getQuestions().get(0).getExplanation()).isEqualTo("Because A");
        assertThat(response.getQuestions().get(1).getCorrectOptionIds()).containsExactly(401L, 402L);
        assertThat(response.getQuestions().get(1).getExplanation()).isEqualTo("Because B and C");
    }

    @Test
    @DisplayName("getAnswerKeysForSession: unknown session throws RESOURCE_NOT_FOUND with 404")
    void getAnswerKeysForSession_unknownSession_throwsNotFound() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });
    }

    @Test
    @DisplayName("getAnswerKeysForSession: different user throws SESSION_FORBIDDEN with 403")
    void getAnswerKeysForSession_differentUser_throwsForbidden() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.getAnswerKeysForSession(SESSION_ID, OTHER_USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("SESSION_FORBIDDEN");
                });
    }

    @Test
    @DisplayName("getAnswerKeysForSession: IN_PROGRESS session throws BAD_REQUEST")
    void getAnswerKeysForSession_inProgressSession_throwsBadRequest() {
        assertAnswerKeysStatusRejected(SessionStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("getAnswerKeysForSession: ABANDONED session throws BAD_REQUEST")
    void getAnswerKeysForSession_abandonedSession_throwsBadRequest() {
        assertAnswerKeysStatusRejected(SessionStatus.ABANDONED);
    }

    @Test
    @DisplayName("SEC-3: getAnswerKeysForSession allows TIMED_OUT when released and blocks when MANUAL unreleased")
    void getAnswerKeysForSession_timedOutSession_respectsReleasePolicy() {
        inProgressSession.setStatus(SessionStatus.TIMED_OUT);
        inProgressSession.setExamWindowId(80L);
        com.vsatcompass.api.entity.ExamWindow window = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(80L)
                .examId(EXAM_ID)
                .resultPolicy(com.vsatcompass.api.entity.enums.ResultReleasePolicy.MANUAL)
                .resultsReleased(false)
                .build();
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examWindowRepository.findById(80L)).thenReturn(Optional.of(window));

        assertThatThrownBy(() -> sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("RESULT_NOT_RELEASED");
                });

        window.setResultsReleased(true);
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findAllById(List.of(QUESTION_ID)))
                .thenReturn(List.of(question(QUESTION_ID, "Exp")));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(List.of(QUESTION_ID)))
                .thenReturn(List.of(option(301L, QUESTION_ID, true, 1)));

        SessionAnswerKeysResponse res = sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID);
        assertThat(res.getQuestions()).hasSize(1);
    }

    @Test
    @DisplayName("getAnswerKeysForSession: empty exam question list returns empty questions")
    void getAnswerKeysForSession_emptyExamQuestions_returnsEmptyList() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(Collections.emptyList());

        SessionAnswerKeysResponse response =
                sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID);

        assertThat(response.getSessionId()).isEqualTo(SESSION_ID);
        assertThat(response.getExamId()).isEqualTo(EXAM_ID);
        assertThat(response.getQuestions()).isEmpty();
    }

    // ===== submitAnswer (server-side scoring) =====

    @Test
    @DisplayName("submitAnswer: happy path persists a single answer row and updates answeredCount")
    void submitAnswer_happyPath_persistsRow() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(option(301L, QUESTION_ID, true, 1)));
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.empty());
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setSelectedOptionId(301L);
        req.setBookmarked(false);
        req.setTimeSpentSeconds(12);

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> cap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(cap.capture());
        SessionAnswer saved = cap.getValue();
        assertThat(saved.getSessionId()).isEqualTo(SESSION_ID);
        assertThat(saved.getQuestionId()).isEqualTo(QUESTION_ID);
        assertThat(saved.getQuestionOrder()).isEqualTo(1);
        assertThat(saved.getSelectedOptionId()).isEqualTo(301L);
        assertThat(saved.getIsCorrect()).isTrue();
        assertThat(saved.getIsBookmarked()).isFalse();
        assertThat(saved.getTimeSpentSeconds()).isEqualTo(12);
        assertThat(saved.getAnsweredAt()).isNotNull();
    }

    @Test
    @DisplayName("submitAnswer: second submission for the same question replaces the previous row (idempotent)")
    void submitAnswer_idempotent_replacesExistingRow() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(
                        option(301L, QUESTION_ID, true, 1),
                        option(302L, QUESTION_ID, false, 2)
                ));
        SessionAnswer previous = SessionAnswer.builder()
                .id(9001L)
                .sessionId(SESSION_ID)
                .questionId(QUESTION_ID)
                .questionOrder(1)
                .selectedOptionId(301L)
                .isCorrect(true)
                .isBookmarked(false)
                .build();
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.of(previous));
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setSelectedOptionId(302L);

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> cap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(cap.capture());
        assertThat(cap.getValue().getId()).isEqualTo(previous.getId());
        assertThat(cap.getValue().getSelectedOptionId()).isEqualTo(302L);
        assertThat(cap.getValue().getIsCorrect()).isFalse();
    }

    @Test
    @DisplayName("submitAnswer: option not belonging to the question throws BAD_REQUEST")
    void submitAnswer_optionOutOfScope_throwsBadRequest() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(option(301L, QUESTION_ID, true, 1)));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setSelectedOptionId(999L);

        assertThatThrownBy(() -> sessionService.submitAnswer(USER_ID, SESSION_ID, req))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(sessionAnswerRepository, never()).save(any(SessionAnswer.class));
    }

    @Test
    @DisplayName("submitAnswer: already SUBMITTED session throws SESSION_ALREADY_SUBMITTED (anti-replay)")
    void submitAnswer_alreadySubmitted_throwsConflict() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setSelectedOptionId(301L);

        assertThatThrownBy(() -> sessionService.submitAnswer(USER_ID, SESSION_ID, req))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SESSION_ALREADY_SUBMITTED");
                });

        verify(sessionAnswerRepository, never()).save(any(SessionAnswer.class));
    }

    // ===== serverSubmit (server-side scoring) =====

    @Test
    @DisplayName("serverSubmit: happy path marks SUBMITTED and computes score from stored answers")
    void serverSubmit_happyPath_marksSubmittedAndScoresFromStored() {
        SessionAnswer a1 = SessionAnswer.builder()
                .id(1L).sessionId(SESSION_ID).questionId(QUESTION_ID).questionOrder(1)
                .selectedOptionId(301L).isCorrect(true).isBookmarked(false).build();
        SessionAnswer a2 = SessionAnswer.builder()
                .id(2L).sessionId(SESSION_ID).questionId(SECOND_QUESTION_ID).questionOrder(2)
                .selectedOptionId(402L).isCorrect(false).isBookmarked(false).build();
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of(a1, a2));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(
                        examQuestion(QUESTION_ID, 1),
                        examQuestion(SECOND_QUESTION_ID, 2)
                ));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionResponse.SessionInfo info = sessionService.serverSubmit(USER_ID, SESSION_ID);

        assertThat(info.getStatus()).isEqualTo("SUBMITTED");
        assertThat(info.getCorrectCount()).isEqualTo(1);
        assertThat(info.getTotalQuestions()).isEqualTo(2);
        assertThat(info.getScorePercentage()).isEqualByComparingTo(BigDecimal.valueOf(50.00));
        assertThat(info.getOrderedQuestionIds()).containsExactly(QUESTION_ID, SECOND_QUESTION_ID);
        assertThat(info.getSubmittedAt()).isNotNull();

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        ExamSession saved = cap.getValue();
        assertThat(saved.getStatus()).isEqualTo(SessionStatus.SUBMITTED);
        assertThat(saved.getAnsweredCount()).isEqualTo(2);
        assertThat(saved.getCorrectCount()).isEqualTo(1);
        assertThat(saved.getWrongCount()).isEqualTo(1);
        assertThat(saved.getSkippedCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("serverSubmit: partially answered session sets skippedCount = total - answered")
    void serverSubmit_partialAnswer_setsSkippedCount() {
        SessionAnswer a1 = SessionAnswer.builder()
                .id(1L).sessionId(SESSION_ID).questionId(QUESTION_ID).questionOrder(1)
                .selectedOptionId(301L).isCorrect(true).isBookmarked(false).build();
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of(a1));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(
                        examQuestion(QUESTION_ID, 1),
                        examQuestion(SECOND_QUESTION_ID, 2)
                ));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionResponse.SessionInfo info = sessionService.serverSubmit(USER_ID, SESSION_ID);

        assertThat(info.getTotalQuestions()).isEqualTo(2);
        assertThat(info.getCorrectCount()).isEqualTo(1);
        assertThat(info.getScorePercentage()).isEqualByComparingTo(BigDecimal.valueOf(50.00));

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        ExamSession saved = cap.getValue();
        assertThat(saved.getAnsweredCount()).isEqualTo(1);
        assertThat(saved.getSkippedCount()).isEqualTo(1);
        assertThat(saved.getWrongCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("serverSubmit: exam with no questions throws BAD_REQUEST")
    void serverSubmit_emptyExam_throwsBadRequest() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> sessionService.serverSubmit(USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("serverSubmit: different user throws SESSION_FORBIDDEN")
    void serverSubmit_differentUser_throwsForbidden() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.serverSubmit(OTHER_USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("SESSION_FORBIDDEN");
                });
    }

    @Test
    @DisplayName("serverSubmit: already submitted session throws SESSION_ALREADY_SUBMITTED (anti-replay)")
    void serverSubmit_alreadySubmitted_throwsConflict() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.serverSubmit(USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SESSION_ALREADY_SUBMITTED");
                });
    }


    @Test
    @DisplayName("submitAnswer: TRUE_FALSE payload evaluates propositions and awards V-SAT tiered points")
    void submitAnswer_trueFalsePayload_scoresTieredPoints() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));

        Question tfQuestion = Question.builder()
                .id(QUESTION_ID)
                .questionCode("TF-001")
                .questionType(QuestionType.TRUE_FALSE)
                .build();
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(tfQuestion));

        List<QuestionOption> tfOptions = List.of(
                QuestionOption.builder().id(101L).questionId(QUESTION_ID).optionLabel("a").isCorrect(true).displayOrder(1).build(),
                QuestionOption.builder().id(102L).questionId(QUESTION_ID).optionLabel("b").isCorrect(false).displayOrder(2).build(),
                QuestionOption.builder().id(103L).questionId(QUESTION_ID).optionLabel("c").isCorrect(true).displayOrder(3).build(),
                QuestionOption.builder().id(104L).questionId(QUESTION_ID).optionLabel("d").isCorrect(false).displayOrder(4).build()
        );
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(tfOptions);
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.empty());
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setAnswerPayload(Map.of("a", true, "b", false, "c", true, "d", true));

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> cap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(cap.capture());
        SessionAnswer saved = cap.getValue();
        assertThat(saved.getCorrectSubitems()).isEqualTo(3);
        assertThat(saved.getTotalSubitems()).isEqualTo(4);
        assertThat(saved.getIsCorrect()).isFalse();
        assertThat(saved.getRawPointsAwarded()).isEqualByComparingTo(BigDecimal.valueOf(3.0));
    }

    @Test
    @DisplayName("submitAnswer: MATCHING payload evaluates paired items")
    void submitAnswer_matchingPayload_scoresPairs() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));

        Question matchQuestion = Question.builder()
                .id(QUESTION_ID)
                .questionCode("MATCH-001")
                .questionType(QuestionType.MATCHING)
                .build();
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(matchQuestion));

        List<QuestionOption> matchOptions = List.of(
                QuestionOption.builder().id(201L).questionId(QUESTION_ID).optionLabel("1").optionText("⇄ Cột 2: A").isCorrect(true).displayOrder(1).build(),
                QuestionOption.builder().id(202L).questionId(QUESTION_ID).optionLabel("2").optionText("⇄ Cột 2: C").isCorrect(true).displayOrder(2).build()
        );
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(matchOptions);
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.empty());
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setAnswerPayload(Map.of("1", "A", "2", "C"));

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> cap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(cap.capture());
        SessionAnswer saved = cap.getValue();
        assertThat(saved.getCorrectSubitems()).isEqualTo(2);
        assertThat(saved.getTotalSubitems()).isEqualTo(2);
        assertThat(saved.getIsCorrect()).isTrue();
        assertThat(saved.getRawPointsAwarded()).isEqualByComparingTo(BigDecimal.valueOf(3.0));
    }

    @Test
    @DisplayName("submitAnswer: SHORT_ANSWER payload evaluates numeric string value")
    void submitAnswer_shortAnswerPayload_evaluatesValue() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));

        Question saQuestion = Question.builder()
                .id(QUESTION_ID)
                .questionCode("SA-001")
                .questionType(QuestionType.SHORT_ANSWER)
                .build();
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(saQuestion));

        List<QuestionOption> saOptions = List.of(
                QuestionOption.builder().id(301L).questionId(QUESTION_ID).optionLabel("Đáp án").optionText("37").isCorrect(true).displayOrder(1).build()
        );
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(saOptions);
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.empty());
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setAnswerPayload(Map.of("value", "37"));

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> cap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(cap.capture());
        SessionAnswer saved = cap.getValue();
        assertThat(saved.getCorrectSubitems()).isEqualTo(1);
        assertThat(saved.getIsCorrect()).isTrue();
        assertThat(saved.getRawPointsAwarded()).isEqualByComparingTo(BigDecimal.valueOf(6.0));
    }

    @Test
    @DisplayName("getQuestionForSession: MATCHING question hides answer key after arrow and populates matchingChoices")
    void getQuestionForSession_matchingQuestion_hidesAnswerKeyAndPopulatesChoices() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));

        Question matchQuestion = Question.builder()
                .id(QUESTION_ID)
                .questionCode("MATCH-002")
                .questionType(QuestionType.MATCHING)
                .questionText("Nối cột")
                .build();
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(matchQuestion));

        List<QuestionOption> matchOptions = List.of(
                QuestionOption.builder().id(201L).questionId(QUESTION_ID).optionLabel("1").optionText("Mệnh đề 1 ⇄ Cột 2: A").isCorrect(true).displayOrder(1).build(),
                QuestionOption.builder().id(202L).questionId(QUESTION_ID).optionLabel("2").optionText("Mệnh đề 2 ⇄ B").isCorrect(true).displayOrder(2).build()
        );
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(matchOptions);

        List<QuestionMatchingChoice> choices = List.of(
                QuestionMatchingChoice.builder().id(10L).questionId(QUESTION_ID).choiceKey("A").choiceText("Lựa chọn A").displayOrder(1).build(),
                QuestionMatchingChoice.builder().id(11L).questionId(QUESTION_ID).choiceKey("B").choiceText("Lựa chọn B").displayOrder(2).build()
        );
        when(questionMatchingChoiceRepository.findByQuestionIdOrderByDisplayOrderAsc(QUESTION_ID))
                .thenReturn(choices);

        SessionQuestionContentResponse res = sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID);

        assertThat(res.getOptions()).hasSize(2);
        assertThat(res.getOptions().get(0).getContent()).isEqualTo("Mệnh đề 1");
        assertThat(res.getOptions().get(0).getOptionLabel()).isEqualTo("1");
        assertThat(res.getOptions().get(1).getContent()).isEqualTo("Mệnh đề 2");
        assertThat(res.getOptions().get(1).getOptionLabel()).isEqualTo("2");

        assertThat(res.getMatchingChoices()).hasSize(2);
        assertThat(res.getMatchingChoices().get(0).getKey()).isEqualTo("A");
        assertThat(res.getMatchingChoices().get(0).getText()).isEqualTo("Lựa chọn A");
    }

    @Test
    @DisplayName("submitAnswer: MATCHING does not falsely match C in CỘT")
    void submitAnswer_matchingPayload_doesNotFalselyMatchCInCot() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));

        Question matchQuestion = Question.builder()
                .id(QUESTION_ID)
                .questionCode("MATCH-003")
                .questionType(QuestionType.MATCHING)
                .build();
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(matchQuestion));

        List<QuestionOption> matchOptions = List.of(
                QuestionOption.builder().id(201L).questionId(QUESTION_ID).optionLabel("1").optionText("Mệnh đề 1 ⇄ Cột 2: A").isCorrect(true).displayOrder(1).build()
        );
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(matchOptions);
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.empty());
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        // User answers "C", which used to match "CỘT" with contains(), but should be false now
        req.setAnswerPayload(Map.of("1", "C"));

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> cap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(cap.capture());
        SessionAnswer saved = cap.getValue();
        assertThat(saved.getCorrectSubitems()).isEqualTo(0);
        assertThat(saved.getIsCorrect()).isFalse();
        assertThat(saved.getRawPointsAwarded()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("submitAnswer: MATCHING with empty options awards 0 points")
    void submitAnswer_matchingEmptyOptions_awardsZeroPoints() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));

        Question matchQuestion = Question.builder()
                .id(QUESTION_ID)
                .questionCode("MATCH-EMPTY")
                .questionType(QuestionType.MATCHING)
                .build();
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(matchQuestion));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(Collections.emptyList());
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.empty());
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setAnswerPayload(Map.of("1", "A", "2", "B"));

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> cap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(cap.capture());
        SessionAnswer saved = cap.getValue();
        assertThat(saved.getCorrectSubitems()).isEqualTo(0);
        assertThat(saved.getTotalSubitems()).isEqualTo(0);
        assertThat(saved.getIsCorrect()).isFalse();
        assertThat(saved.getRawPointsAwarded()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("getAnswerKeysForSession: populates correctTrueFalse, correctShortAnswer, and correctMatching")
    void getAnswerKeysForSession_populatesAllAnswerKeyTypes() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        Long tfQuestionId = 101L;
        Long saQuestionId = 102L;
        Long matchQuestionId = 103L;

        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(
                        examQuestion(tfQuestionId, 1),
                        examQuestion(saQuestionId, 2),
                        examQuestion(matchQuestionId, 3)
                ));

        Question tfQ = Question.builder().id(tfQuestionId).questionCode("TF-1").questionType(QuestionType.TRUE_FALSE).explanation("TF exp").build();
        Question saQ = Question.builder().id(saQuestionId).questionCode("SA-1").questionType(QuestionType.SHORT_ANSWER).explanation("SA exp").build();
        Question matchQ = Question.builder().id(matchQuestionId).questionCode("MATCH-1").questionType(QuestionType.MATCHING).explanation("Match exp").build();

        when(questionRepository.findAllById(List.of(tfQuestionId, saQuestionId, matchQuestionId)))
                .thenReturn(List.of(tfQ, saQ, matchQ));

        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(
                List.of(tfQuestionId, saQuestionId, matchQuestionId)))
                .thenReturn(List.of(
                        QuestionOption.builder().id(1L).questionId(tfQuestionId).optionLabel("a").isCorrect(true).displayOrder(1).build(),
                        QuestionOption.builder().id(2L).questionId(tfQuestionId).optionLabel("b").isCorrect(false).displayOrder(2).build(),
                        QuestionOption.builder().id(3L).questionId(saQuestionId).optionLabel("Đáp án").optionText("42").isCorrect(true).displayOrder(1).build(),
                        QuestionOption.builder().id(4L).questionId(matchQuestionId).optionLabel("1").optionText("Ý 1 ⇄ Cột 2: B").isCorrect(true).displayOrder(1).build(),
                        QuestionOption.builder().id(5L).questionId(matchQuestionId).optionLabel("2").optionText("Ý 2 ⇄ D").isCorrect(true).displayOrder(2).build()
                ));

        SessionAnswerKeysResponse response = sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID);

        assertThat(response.getQuestions()).hasSize(3);

        QuestionAnswerKeyResponse tfRes = response.getQuestions().get(0);
        assertThat(tfRes.getCorrectTrueFalse()).isNotNull();
        assertThat(tfRes.getCorrectTrueFalse().get("a")).isTrue();
        assertThat(tfRes.getCorrectTrueFalse().get("b")).isFalse();

        QuestionAnswerKeyResponse saRes = response.getQuestions().get(1);
        assertThat(saRes.getCorrectShortAnswer()).isEqualTo("42");

        QuestionAnswerKeyResponse matchRes = response.getQuestions().get(2);
        assertThat(matchRes.getCorrectMatching()).isNotNull();
        assertThat(matchRes.getCorrectMatching().get("1")).isEqualTo("B");
        assertThat(matchRes.getCorrectMatching().get("2")).isEqualTo("D");
    }

    // ===== T1-BACKEND-SESSION-SYNC: delete answer, getSessionAnswers, audio-plays =====

    @Test
    @DisplayName("submitAnswer: empty payload and null selectedOptionId deletes existing answer and updates answeredCount")
    void submitAnswer_emptyPayload_deletesExistingAnswerAndUpdatesCount() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));

        SessionAnswer existing = SessionAnswer.builder()
                .id(999L)
                .sessionId(SESSION_ID)
                .questionId(QUESTION_ID)
                .questionOrder(1)
                .selectedOptionId(301L)
                .isBookmarked(true)
                .build();
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID))
                .thenReturn(Optional.of(existing));
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(0L);
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setSelectedOptionId(null);
        req.setAnswerPayload(Map.of());

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        verify(sessionAnswerRepository).delete(existing);
        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        assertThat(cap.getValue().getAnsweredCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("getSessionAnswers: happy path returns answers without exposing correctness when IN_PROGRESS")
    void getSessionAnswers_inProgress_returnsAnswersWithoutCorrectness() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        SessionAnswer a1 = SessionAnswer.builder()
                .id(1L)
                .sessionId(SESSION_ID)
                .questionId(QUESTION_ID)
                .questionOrder(1)
                .selectedOptionId(301L)
                .answerPayload(Map.of("a", true))
                .isBookmarked(true)
                .timeSpentSeconds(15)
                .isCorrect(true)
                .rawPointsAwarded(BigDecimal.valueOf(6.0))
                .correctSubitems(4)
                .build();
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of(a1));

        List<SessionAnswerResponse> answers = sessionService.getSessionAnswers(SESSION_ID, USER_ID);

        assertThat(answers).hasSize(1);
        SessionAnswerResponse resp = answers.get(0);
        assertThat(resp.getQuestionId()).isEqualTo(QUESTION_ID);
        assertThat(resp.getQuestionOrder()).isEqualTo(1);
        assertThat(resp.getSelectedOptionId()).isEqualTo(301L);
        assertThat(resp.getAnswerPayload()).isEqualTo(Map.of("a", true));
        assertThat(resp.getBookmarked()).isTrue();
        assertThat(resp.getTimeSpentSeconds()).isEqualTo(15);

        // Verify SessionAnswerResponse does not have isCorrect, rawPointsAwarded, correctSubitems
        assertThat(Arrays.stream(SessionAnswerResponse.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName))
                .doesNotContain("isCorrect", "rawPointsAwarded", "correctSubitems");
    }

    @Test
    @DisplayName("getSessionAnswers: SUBMITTED session is also allowed")
    void getSessionAnswers_submitted_allowed() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(Collections.emptyList());

        List<SessionAnswerResponse> answers = sessionService.getSessionAnswers(SESSION_ID, USER_ID);

        assertThat(answers).isNotNull();
        assertThat(answers).isEmpty();
    }

    @Test
    @DisplayName("recordAudioPlay: increments playCount and throws 409 when exceeding maxPlays")
    void recordAudioPlay_incrementsAndEnforcesMaxPlays() {
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.existsByExamIdAndQuestionId(EXAM_ID, QUESTION_ID)).thenReturn(true);
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(question(QUESTION_ID, "Exp")));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.RecordAudioPlay req = SessionRequest.RecordAudioPlay.builder()
                .audioKey("q:" + QUESTION_ID)
                .build();

        // 1st play: 0 -> 1
        AudioPlayResponse resp1 = sessionService.recordAudioPlay(SESSION_ID, USER_ID, req);
        assertThat(resp1.getPlayCount()).isEqualTo(1);
        assertThat(resp1.getMaxPlays()).isEqualTo(2);
        assertThat(resp1.isAllowed()).isTrue();

        // 2nd play: 1 -> 2
        AudioPlayResponse resp2 = sessionService.recordAudioPlay(SESSION_ID, USER_ID, req);
        assertThat(resp2.getPlayCount()).isEqualTo(2);
        assertThat(resp2.getMaxPlays()).isEqualTo(2);
        assertThat(resp2.isAllowed()).isTrue();

        // 3rd play: throws 409 Conflict
        assertThatThrownBy(() -> sessionService.recordAudioPlay(SESSION_ID, USER_ID, req))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getMessage()).contains("Đã hết số lượt nghe tối đa");
                });
    }

    @Test
    @DisplayName("recordAudioPlay: rejects audioKey not belonging to exam with 404")
    void recordAudioPlay_audioKeyNotInExam_throwsNotFound() {
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.existsByExamIdAndQuestionId(EXAM_ID, SECOND_QUESTION_ID)).thenReturn(false);

        // Question key not in exam
        SessionRequest.RecordAudioPlay reqQ = SessionRequest.RecordAudioPlay.builder()
                .audioKey("q:" + SECOND_QUESTION_ID)
                .build();

        assertThatThrownBy(() -> sessionService.recordAudioPlay(SESSION_ID, USER_ID, reqQ))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });

        // Group key not in exam
        SessionRequest.RecordAudioPlay reqG = SessionRequest.RecordAudioPlay.builder()
                .audioKey("g:999")
                .build();

        when(examQuestionRepository.existsByExamIdAndQuestionGroupId(EXAM_ID, 999L)).thenReturn(false);

        assertThatThrownBy(() -> sessionService.recordAudioPlay(SESSION_ID, USER_ID, reqG))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });
    }

    @Test
    @DisplayName("getAudioPlayCounts: returns map of play counts for owned session")
    void getAudioPlayCounts_returnsMap() {
        inProgressSession.setAudioPlayCounts(Map.of("q:200", 2));
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        Map<String, Integer> counts = sessionService.getAudioPlayCounts(SESSION_ID, USER_ID);

        assertThat(counts).containsEntry("q:200", 2);
    }

    @Test
    @DisplayName("clientSubmit: unresolvable selectedOptionId scores 0 with null effectiveOptionId instead of 400")
    void clientSubmit_unresolvableOptionId_scoresZeroAndNullsOptionId() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID)).thenReturn(List.of(
                examQuestion(QUESTION_ID, 1),
                examQuestion(SECOND_QUESTION_ID, 2)
        ));

        Question mcq = question(QUESTION_ID, null);
        Question sa = Question.builder()
                .id(SECOND_QUESTION_ID)
                .questionCode("SA-201")
                .questionType(QuestionType.SHORT_ANSWER)
                .build();
        when(questionRepository.findAllById(anyCollection())).thenReturn(List.of(mcq, sa));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(anyCollection()))
                .thenReturn(List.of(
                        QuestionOption.builder().id(1001L).questionId(QUESTION_ID).optionLabel("A").isCorrect(true).build(),
                        QuestionOption.builder().id(2001L).questionId(SECOND_QUESTION_ID).optionLabel("A").optionText("42").isCorrect(true).build()
                ));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.ClientSubmit.ClientSubmitAnswer badMcq = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        badMcq.setQuestionId(QUESTION_ID);
        badMcq.setSelectedOptionId(999999L);

        SessionRequest.ClientSubmit.ClientSubmitAnswer saWithFakeOpt = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        saWithFakeOpt.setQuestionId(SECOND_QUESTION_ID);
        saWithFakeOpt.setSelectedOptionId(SECOND_QUESTION_ID * 10 + 1);
        saWithFakeOpt.setAnswerPayload(Map.of("value", "42"));

        SessionRequest.ClientSubmit req = submitReq(0, 0, 2, 100);
        req.setAnswers(List.of(badMcq, saWithFakeOpt));

        SessionResponse.SessionInfo result = sessionService.clientSubmit(USER_ID, SESSION_ID, req);

        assertThat(result.getCorrectCount()).isEqualTo(1);
        assertThat(result.getRawScore()).isEqualByComparingTo("6.0");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SessionAnswer>> rowsCap = ArgumentCaptor.forClass(List.class);
        verify(sessionAnswerRepository).saveAll(rowsCap.capture());
        assertThat(rowsCap.getValue()).hasSize(2);
        assertThat(rowsCap.getValue()).allSatisfy(r -> assertThat(r.getSelectedOptionId()).isNull());
        assertThat(rowsCap.getValue().get(0).getRawPointsAwarded()).isEqualByComparingTo("0");
        assertThat(rowsCap.getValue().get(1).getRawPointsAwarded()).isEqualByComparingTo("6.0");
    }

    @Test
    @DisplayName("serverSubmit: computes maxRawScore by summing ExamQuestion.maxRawScore")
    void serverSubmit_usesExamQuestionMaxRawScore() {
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        ExamQuestion eq1 = examQuestion(QUESTION_ID, 1);
        eq1.setMaxRawScore(BigDecimal.valueOf(4.0));
        ExamQuestion eq2 = examQuestion(SECOND_QUESTION_ID, 2);
        eq2.setMaxRawScore(BigDecimal.valueOf(8.0));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(eq1, eq2));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of(
                SessionAnswer.builder().sessionId(SESSION_ID).questionId(QUESTION_ID)
                        .isCorrect(true).rawPointsAwarded(BigDecimal.valueOf(4.0)).build()
        ));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionResponse.SessionInfo info = sessionService.serverSubmit(USER_ID, SESSION_ID);

        assertThat(info.getMaxRawScore()).isEqualByComparingTo("12.0");
        assertThat(info.getRawScore()).isEqualByComparingTo("4.0");
        assertThat(info.getScorePercentage()).isEqualByComparingTo("33.33");
    }

    @Test
    @DisplayName("clientSubmit: uses dynamic ScoringProfile rules and QuestionShortAnswerKey numeric tolerance")
    void clientSubmit_usesDynamicScoringProfileAndShortAnswerKey() {
        com.vsatcompass.api.repository.ExamRepository examRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamRepository.class);
        com.vsatcompass.api.repository.ScoringProfileRepository spRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ScoringProfileRepository.class);
        com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository saRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository.class);
        ReflectionTestUtils.setField(sessionService, "examRepository", examRepo);
        ReflectionTestUtils.setField(sessionService, "scoringProfileRepository", spRepo);
        ReflectionTestUtils.setField(sessionService, "questionShortAnswerKeyRepository", saRepo);

        com.vsatcompass.api.entity.Exam exam = com.vsatcompass.api.entity.Exam.builder()
                .id(EXAM_ID)
                .scoringProfileId(88L)
                .build();
        com.vsatcompass.api.entity.ScoringProfile customProfile = com.vsatcompass.api.entity.ScoringProfile.builder()
                .id(88L)
                .code("CUSTOM_SPEC")
                .rules(Map.of(
                        "TRUE_FALSE", Map.of("correctCountPoints", Map.of("0", 0, "1", 0.5, "2", 1.5, "3", 3.0, "4", 8.0)),
                        "SHORT_ANSWER", Map.of("correct", 10.0)
                ))
                .build();

        Question saQ = Question.builder()
                .id(SECOND_QUESTION_ID)
                .questionType(QuestionType.SHORT_ANSWER)
                .build();
        com.vsatcompass.api.entity.QuestionShortAnswerKey saKey = com.vsatcompass.api.entity.QuestionShortAnswerKey.builder()
                .questionId(SECOND_QUESTION_ID)
                .valueType(com.vsatcompass.api.entity.enums.ShortAnswerValueType.NUMERIC)
                .acceptedAnswers(List.of("12.5"))
                .numericValue(new BigDecimal("12.5"))
                .numericTolerance(new BigDecimal("0.1"))
                .trimWhitespace(true)
                .build();

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(SECOND_QUESTION_ID, 1)));
        when(examRepo.findById(EXAM_ID)).thenReturn(Optional.of(exam));
        when(spRepo.findById(88L)).thenReturn(Optional.of(customProfile));
        when(questionRepository.findAllById(anyCollection())).thenReturn(List.of(saQ));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(anyCollection()))
                .thenReturn(List.of());
        when(saRepo.findAllById(anyCollection())).thenReturn(List.of(saKey));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.ClientSubmit req = new SessionRequest.ClientSubmit();
        SessionRequest.ClientSubmit.ClientSubmitAnswer ans = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        ans.setQuestionId(SECOND_QUESTION_ID);
        ans.setAnswerPayload(Map.of("value", "12.55"));
        req.setAnswers(List.of(ans));
        req.setTimeSpentSeconds(45);

        SessionResponse.SessionInfo info = sessionService.clientSubmit(USER_ID, SESSION_ID, req);

        assertThat(info.getCorrectCount()).isEqualTo(1);
        assertThat(info.getRawScore()).isEqualByComparingTo("10.0");
        assertThat(inProgressSession.getScoringProfileCode()).isEqualTo("CUSTOM_SPEC");
    }

    // ===== ResultReleasePolicy enforcement =====

    @Test
    @DisplayName("ResultReleasePolicy.IMMEDIATE_SCORE: shows score on submit, blocks answer-keys with 403 RESULT_NOT_RELEASED")
    void resultReleasePolicy_immediateScore_allowsScoreBlocksKeys() {
        com.vsatcompass.api.entity.ExamWindow window = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(77L)
                .examId(EXAM_ID)
                .resultPolicy(com.vsatcompass.api.entity.enums.ResultReleasePolicy.IMMEDIATE_SCORE)
                .build();
        inProgressSession.setExamWindowId(77L);

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of());
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examWindowRepository.findById(77L)).thenReturn(Optional.of(window));

        SessionResponse.SessionInfo submitted = sessionService.serverSubmit(USER_ID, SESSION_ID);
        assertThat(submitted.getScoreReleased()).isTrue();
        assertThat(submitted.getAnswersReleased()).isFalse();
        assertThat(submitted.getRawScore()).isNotNull();

        assertThatThrownBy(() -> sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("RESULT_NOT_RELEASED");
                });
    }

    @Test
    @DisplayName("ResultReleasePolicy.AFTER_WINDOW_SCORE: hides score before endAt, releases score only after endAt")
    void resultReleasePolicy_afterWindowScore_beforeAndAfterEndAt() {
        com.vsatcompass.api.entity.ExamWindow window = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(78L)
                .examId(EXAM_ID)
                .endAt(java.time.OffsetDateTime.now().plusHours(2))
                .resultPolicy(com.vsatcompass.api.entity.enums.ResultReleasePolicy.AFTER_WINDOW_SCORE)
                .build();
        inProgressSession.setExamWindowId(78L);

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of());
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examWindowRepository.findById(78L)).thenReturn(Optional.of(window));

        SessionResponse.SessionInfo beforeEnd = sessionService.serverSubmit(USER_ID, SESSION_ID);
        assertThat(beforeEnd.getScoreReleased()).isFalse();
        assertThat(beforeEnd.getAnswersReleased()).isFalse();
        assertThat(beforeEnd.getScore()).isNull();
        assertThat(beforeEnd.getRawScore()).isNull();
        assertThat(beforeEnd.getCorrectCount()).isNull();
        assertThat(beforeEnd.getResultAvailableAt()).isEqualTo(window.getEndAt());
        assertThat(inProgressSession.getRawScore()).isNotNull();

        window.setEndAt(java.time.OffsetDateTime.now().minusMinutes(5));
        SessionResponse.SessionInfo afterEnd = sessionService.getSessionResult(SESSION_ID, USER_ID);
        assertThat(afterEnd.getScoreReleased()).isTrue();
        assertThat(afterEnd.getAnswersReleased()).isFalse();
        assertThat(afterEnd.getRawScore()).isNotNull();

        assertThatThrownBy(() -> sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("RESULT_NOT_RELEASED");
                });
    }

    @Test
    @DisplayName("ResultReleasePolicy.AFTER_WINDOW_FULL: hides score & keys before endAt, unlocks both after endAt")
    void resultReleasePolicy_afterWindowFull_beforeAndAfterEndAt() {
        com.vsatcompass.api.entity.ExamWindow window = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(79L)
                .examId(EXAM_ID)
                .endAt(java.time.OffsetDateTime.now().plusHours(1))
                .resultPolicy(com.vsatcompass.api.entity.enums.ResultReleasePolicy.AFTER_WINDOW_FULL)
                .build();
        inProgressSession.setExamWindowId(79L);
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        inProgressSession.setScore(BigDecimal.valueOf(80));
        inProgressSession.setRawScore(BigDecimal.valueOf(120));
        inProgressSession.setMaxRawScore(BigDecimal.valueOf(150));
        inProgressSession.setCorrectCount(20);

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examWindowRepository.findById(79L)).thenReturn(Optional.of(window));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findAllById(List.of(QUESTION_ID)))
                .thenReturn(List.of(question(QUESTION_ID, "Exp")));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(List.of(QUESTION_ID)))
                .thenReturn(List.of(option(1L, QUESTION_ID, true, 1)));

        SessionResponse.SessionInfo locked = sessionService.getSessionResult(SESSION_ID, USER_ID);
        assertThat(locked.getScoreReleased()).isFalse();
        assertThat(locked.getScore()).isNull();
        assertThatThrownBy(() -> sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getCode()).isEqualTo("RESULT_NOT_RELEASED"));

        window.setEndAt(java.time.OffsetDateTime.now().minusMinutes(1));
        SessionResponse.SessionInfo unlocked = sessionService.getSessionResult(SESSION_ID, USER_ID);
        assertThat(unlocked.getScoreReleased()).isTrue();
        assertThat(unlocked.getAnswersReleased()).isTrue();
        assertThat(unlocked.getRawScore()).isEqualByComparingTo("120");
        assertThat(sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID).getQuestions()).hasSize(1);
    }

    @Test
    @DisplayName("ResultReleasePolicy.MANUAL: locked until window.resultsReleased=true")
    void resultReleasePolicy_manual_toggledByResultsReleased() {
        com.vsatcompass.api.entity.ExamWindow window = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(80L)
                .examId(EXAM_ID)
                .resultPolicy(com.vsatcompass.api.entity.enums.ResultReleasePolicy.MANUAL)
                .resultsReleased(false)
                .build();
        inProgressSession.setExamWindowId(80L);

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examWindowRepository.findById(80L)).thenReturn(Optional.of(window));

        SessionRequest.ClientSubmit req = new SessionRequest.ClientSubmit();
        req.setAnswers(List.of());
        req.setTimeSpentSeconds(20);
        SessionResponse.SessionInfo submitted = sessionService.clientSubmit(USER_ID, SESSION_ID, req);
        assertThat(submitted.getScoreReleased()).isFalse();
        assertThat(submitted.getAnswersReleased()).isFalse();
        assertThat(submitted.getRawScore()).isNull();

        window.setResultsReleased(true);
        SessionResponse.SessionInfo released = sessionService.getSessionResult(SESSION_ID, USER_ID);
        assertThat(released.getScoreReleased()).isTrue();
        assertThat(released.getAnswersReleased()).isTrue();
        assertThat(released.getRawScore()).isNotNull();
    }

    // ===== ExamVariant assignment & permuted delivery =====

    @Test
    @DisplayName("startSession assigns persisted ExamVariant and returns permuted orderedQuestionIds")
    void startSession_assignsVariantAndReturnsPermutedQuestions() {
        com.vsatcompass.api.repository.ExamVariantRepository variantRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamVariantRepository.class);
        com.vsatcompass.api.repository.ExamVariantQuestionRepository vqRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamVariantQuestionRepository.class);
        ReflectionTestUtils.setField(sessionService, "examVariantRepository", variantRepo);
        ReflectionTestUtils.setField(sessionService, "examVariantQuestionRepository", vqRepo);

        com.vsatcompass.api.entity.ExamVariant v101 = com.vsatcompass.api.entity.ExamVariant.builder()
                .id(301L).examId(EXAM_ID).variantCode("101").build();
        com.vsatcompass.api.entity.ExamVariant v102 = com.vsatcompass.api.entity.ExamVariant.builder()
                .id(302L).examId(EXAM_ID).variantCode("102").build();

        ExamQuestion eq1 = examQuestion(QUESTION_ID, 1); // id 1200
        ExamQuestion eq2 = examQuestion(SECOND_QUESTION_ID, 2); // id 1201

        when(variantRepo.findByExamIdOrderByVariantCodeAsc(EXAM_ID)).thenReturn(List.of(v101, v102));
        com.vsatcompass.api.repository.ExamVariantQuestionRepository.VariantQuestionCount vc301 =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamVariantQuestionRepository.VariantQuestionCount.class);
        when(vc301.getVariantId()).thenReturn(301L);
        when(vc301.getCount()).thenReturn(2L);
        com.vsatcompass.api.repository.ExamVariantQuestionRepository.VariantQuestionCount vc302 =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamVariantQuestionRepository.VariantQuestionCount.class);
        when(vc302.getVariantId()).thenReturn(302L);
        when(vc302.getCount()).thenReturn(2L);
        when(vqRepo.countByVariantIds(List.of(301L, 302L))).thenReturn(List.of(vc301, vc302));
        when(examSessionRepository.countByExamId(EXAM_ID)).thenReturn(1L); // userId=7 + 1 = 8 % 2 = 0 -> v101
        when(variantRepo.findById(301L)).thenReturn(Optional.of(v101));
        when(vqRepo.findByVariantIdOrderByQuestionOrderAsc(301L)).thenReturn(List.of(
                com.vsatcompass.api.entity.ExamVariantQuestion.builder()
                        .variantId(301L).examQuestionId(eq2.getId()).questionOrder(1).build(),
                com.vsatcompass.api.entity.ExamVariantQuestion.builder()
                        .variantId(301L).examQuestionId(eq1.getId()).questionOrder(2).build()
        ));
        mockOrderedExamQuestions(List.of(eq1, eq2));
        mockStartSessionSave();

        SessionResponse.SessionInfo info = sessionService.startSession(USER_ID, startReq(EXAM_ID, "MOCK_EXAM", 2));

        assertThat(info.getVariantId()).isEqualTo(301L);
        assertThat(info.getVariantCode()).isEqualTo("101");
        assertThat(info.getOrderedQuestionIds()).containsExactly(SECOND_QUESTION_ID, QUESTION_ID);
        verify(vqRepo).countByVariantIds(List.of(301L, 302L));
        verify(vqRepo, never()).countByVariantId(any());
    }

    @Test
    @DisplayName("getQuestionForSession applies variant optionOrder (relabeling A..D while keeping option IDs) and subitemOrder")
    void getQuestionForSession_appliesVariantPermutation() {
        com.vsatcompass.api.repository.ExamVariantQuestionRepository vqRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamVariantQuestionRepository.class);
        ReflectionTestUtils.setField(sessionService, "examVariantQuestionRepository", vqRepo);

        inProgressSession.setVariantId(301L);
        ExamQuestion eqMcq = examQuestion(QUESTION_ID, 1);
        Question qMcq = question(QUESTION_ID, null);
        List<QuestionOption> opts = List.of(
                QuestionOption.builder().id(11L).questionId(QUESTION_ID).optionLabel("A").optionText("First").isCorrect(true).displayOrder(1).build(),
                QuestionOption.builder().id(12L).questionId(QUESTION_ID).optionLabel("B").optionText("Second").isCorrect(false).displayOrder(2).build(),
                QuestionOption.builder().id(13L).questionId(QUESTION_ID).optionLabel("C").optionText("Third").isCorrect(false).displayOrder(3).build(),
                QuestionOption.builder().id(14L).questionId(QUESTION_ID).optionLabel("D").optionText("Fourth").isCorrect(false).displayOrder(4).build()
        );

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID)).thenReturn(Optional.of(eqMcq));
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(qMcq));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID)).thenReturn(opts);
        when(vqRepo.findByVariantIdAndExamQuestionId(301L, eqMcq.getId())).thenReturn(Optional.of(
                com.vsatcompass.api.entity.ExamVariantQuestion.builder()
                        .variantId(301L)
                        .examQuestionId(eqMcq.getId())
                        .questionOrder(5)
                        .optionOrder(List.of(14L, 12L, 11L, 13L))
                        .build()
        ));

        SessionQuestionContentResponse content = sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID);

        assertThat(content.getOrder()).isEqualTo(5);
        assertThat(content.getOptions()).extracting(QuestionOptionContentResponse::getId)
                .containsExactly(14L, 12L, 11L, 13L);
        assertThat(content.getOptions()).extracting(QuestionOptionContentResponse::getOptionLabel)
                .containsExactly("A", "B", "C", "D");
    }

    // ===== SEC-3: Access Control, Server Timer & Violation Guard =====

    @Test
    @DisplayName("SEC-3: startSession rejects DRAFT or PAID exam when examRepository is present")
    void startSession_draftOrPaidExam_throwsForbidden() {
        com.vsatcompass.api.repository.ExamRepository examRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamRepository.class);
        ReflectionTestUtils.setField(sessionService, "examRepository", examRepo);

        com.vsatcompass.api.entity.Exam draftExam = com.vsatcompass.api.entity.Exam.builder()
                .id(EXAM_ID)
                .status(com.vsatcompass.api.entity.enums.ExamStatus.DRAFT)
                .pricingType(com.vsatcompass.api.entity.enums.ExamPricingType.FREE)
                .durationMinutes(90)
                .build();
        when(examRepo.findById(EXAM_ID)).thenReturn(Optional.of(draftExam));

        assertThatThrownBy(() -> sessionService.startSession(USER_ID, startReq(EXAM_ID, "MOCK_EXAM", 10)))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        com.vsatcompass.api.entity.Exam paidExam = com.vsatcompass.api.entity.Exam.builder()
                .id(EXAM_ID)
                .status(com.vsatcompass.api.entity.enums.ExamStatus.PUBLISHED)
                .pricingType(com.vsatcompass.api.entity.enums.ExamPricingType.PAID)
                .durationMinutes(90)
                .build();
        when(examRepo.findById(EXAM_ID)).thenReturn(Optional.of(paidExam));

        assertThatThrownBy(() -> sessionService.startSession(USER_ID, startReq(EXAM_ID, "MOCK_EXAM", 10)))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("SEC-3: startSession rejects missing examWindowId when exam only has SCHEDULED_MOCK windows")
    void startSession_scheduledOnlyExamWithoutWindowId_throwsBadRequest() {
        com.vsatcompass.api.entity.ExamWindow scheduledWindow = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(501L)
                .examId(EXAM_ID)
                .mode(com.vsatcompass.api.entity.enums.ExamDeliveryMode.SCHEDULED_MOCK)
                .build();
        when(examWindowRepository.findByExamIdOrderByCreatedAtDesc(EXAM_ID))
                .thenReturn(List.of(scheduledWindow));

        assertThatThrownBy(() -> sessionService.startSession(USER_ID, startReq(EXAM_ID, "MOCK_EXAM", 10)))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("SEC-3: startSession computes and stores deadlineAt from exam durationMinutes")
    void startSession_computesDeadlineAtFromExamDuration() {
        com.vsatcompass.api.repository.ExamRepository examRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamRepository.class);
        ReflectionTestUtils.setField(sessionService, "examRepository", examRepo);

        com.vsatcompass.api.entity.Exam exam = com.vsatcompass.api.entity.Exam.builder()
                .id(EXAM_ID)
                .status(com.vsatcompass.api.entity.enums.ExamStatus.PUBLISHED)
                .pricingType(com.vsatcompass.api.entity.enums.ExamPricingType.FREE)
                .durationMinutes(60)
                .build();
        when(examRepo.findById(EXAM_ID)).thenReturn(Optional.of(exam));
        mockStartSessionSave();
        mockOrderedExamQuestions(Collections.emptyList());

        sessionService.startSession(USER_ID, startReq(EXAM_ID, "MOCK_EXAM", 10));

        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        ExamSession saved = cap.getValue();
        assertThat(saved.getDeadlineAt()).isNotNull();
        long diffMin = java.time.Duration.between(saved.getStartedAt(), saved.getDeadlineAt()).toMinutes();
        assertThat(diffMin).isEqualTo(60L);
    }

    @Test
    @DisplayName("SEC-3: submitAnswer rejects updates past deadlineAt + grace")
    void submitAnswer_pastDeadline_throwsConflict() {
        inProgressSession.setDeadlineAt(OffsetDateTime.now().minusMinutes(5));
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setSelectedOptionId(301L);

        assertThatThrownBy(() -> sessionService.submitAnswer(USER_ID, SESSION_ID, req))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));

        verify(sessionAnswerRepository, never()).save(any());
    }

    @Test
    @DisplayName("SEC-3: clientSubmit ignores spoofed client timeSpentSeconds and rejects late submission")
    void clientSubmit_usesServerElapsedTimeAndRejectsLate() {
        inProgressSession.setStartedAt(OffsetDateTime.now().minusSeconds(600));
        inProgressSession.setDeadlineAt(OffsetDateTime.now().plusMinutes(30));
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.ClientSubmit req = submitReq(0.0, 0, 1, 5); // spoofed 5s
        req.setAnswers(List.of());
        SessionResponse.SessionInfo info = sessionService.clientSubmit(USER_ID, SESSION_ID, req);
        assertThat(info.getTimeSpentSeconds()).isBetween(600, 605);

        inProgressSession.setStatus(SessionStatus.IN_PROGRESS);
        inProgressSession.setDeadlineAt(OffsetDateTime.now().minusMinutes(5));
        assertThatThrownBy(() -> sessionService.clientSubmit(USER_ID, SESSION_ID, req))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));
    }

    @Test
    @DisplayName("SEC-3: recordViolation does not increment violationCount when session already SUBMITTED")
    void recordViolation_afterSubmitted_doesNotIncrement() {
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        inProgressSession.setViolationCount(1);
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        SessionRequest.RecordViolation req = new SessionRequest.RecordViolation();
        req.setViolationType("TAB_SWITCH");
        SessionResponse.ViolationResult res = sessionService.recordViolation(USER_ID, SESSION_ID, req);

        assertThat(res.getViolationCount()).isEqualTo(1);
        assertThat(res.getAutoSubmitted()).isFalse();
        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("SEC-3: recordViolation hides score when ResultReleasePolicy.MANUAL is unreleased")
    void recordViolation_afterSubmittedManualUnreleased_hidesScore() {
        com.vsatcompass.api.entity.ExamWindow window = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(81L)
                .examId(EXAM_ID)
                .resultPolicy(com.vsatcompass.api.entity.enums.ResultReleasePolicy.MANUAL)
                .resultsReleased(false)
                .build();
        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        inProgressSession.setExamWindowId(81L);
        inProgressSession.setScore(BigDecimal.valueOf(95.00));
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examWindowRepository.findById(81L)).thenReturn(Optional.of(window));

        SessionRequest.RecordViolation req = new SessionRequest.RecordViolation();
        req.setViolationType("TAB_SWITCH");
        SessionResponse.ViolationResult res = sessionService.recordViolation(USER_ID, SESSION_ID, req);

        assertThat(res.getScore()).isNull();
    }

    @Test
    @DisplayName("SEC-3: startSession acquires advisory lock before checking maxAttempts")
    void startSession_withWindowMaxAttempts_acquiresUserWindowLockFirst() {
        com.vsatcompass.api.entity.ExamWindow window = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(502L)
                .examId(EXAM_ID)
                .mode(com.vsatcompass.api.entity.enums.ExamDeliveryMode.SCHEDULED_MOCK)
                .startAt(OffsetDateTime.now().minusMinutes(5))
                .endAt(OffsetDateTime.now().plusMinutes(60))
                .maxAttempts(1)
                .build();
        when(examWindowRepository.findById(502L)).thenReturn(Optional.of(window));
        when(examSessionRepository.countByUserIdAndExamWindowId(USER_ID, 502L)).thenReturn(0L);
        mockStartSessionSave();
        mockOrderedExamQuestions(Collections.emptyList());

        SessionRequest.StartSession req = startReq(EXAM_ID, "SCHEDULED_MOCK", 10);
        req.setExamWindowId(502L);
        sessionService.startSession(USER_ID, req);

        var inOrder = org.mockito.Mockito.inOrder(examSessionRepository);
        inOrder.verify(examSessionRepository).acquireUserWindowStartLock(USER_ID, 502L);
        inOrder.verify(examSessionRepository).countByUserIdAndExamWindowId(USER_ID, 502L);
    }

    @Test
    @DisplayName("MON-1: startSession blocks unentitled PAID exam with 403 and consumes attempt when entitled")
    void startSession_paidExamChecksAndConsumesEntitlement() {
        var examRepo = org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamRepository.class);
        var entitlementService = org.mockito.Mockito.mock(com.vsatcompass.api.service.EntitlementService.class);
        ReflectionTestUtils.setField(sessionService, "examRepository", examRepo);
        ReflectionTestUtils.setField(sessionService, "entitlementService", entitlementService);

        com.vsatcompass.api.entity.Exam paidExam = com.vsatcompass.api.entity.Exam.builder()
                .id(EXAM_ID)
                .examCode("PAID_01")
                .title("Paid Math")
                .subjectId(1L)
                .durationMinutes(90)
                .pricingType(com.vsatcompass.api.entity.enums.ExamPricingType.PAID)
                .price(new BigDecimal("50000.00"))
                .status(com.vsatcompass.api.entity.enums.ExamStatus.PUBLISHED)
                .build();
        when(examRepo.findById(EXAM_ID)).thenReturn(Optional.of(paidExam));
        when(entitlementService.hasExamAccess(USER_ID, paidExam)).thenReturn(false);

        SessionRequest.StartSession req = startReq(EXAM_ID, "MOCK_EXAM", 25);
        assertThatThrownBy(() -> sessionService.startSession(USER_ID, req))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(entitlementService, never()).consumeExamAccessIfPaid(any(), any());

        when(entitlementService.hasExamAccess(USER_ID, paidExam)).thenReturn(true);
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> {
            ExamSession s = inv.getArgument(0);
            s.setId(888L);
            return s;
        });
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID)).thenReturn(List.of());

        SessionResponse.SessionInfo started = sessionService.startSession(USER_ID, req);
        assertThat(started.getId()).isEqualTo(888L);
        verify(entitlementService).consumeExamAccessIfPaid(USER_ID, paidExam);
    }

    @Test
    @DisplayName("P1-1: getAnswerKeysForSession reads QuestionShortAnswerKey when options are empty")
    void getAnswerKeysForSession_readsShortAnswerKeyTable() {
        var saKeyRepo = org.mockito.Mockito.mock(com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository.class);
        ReflectionTestUtils.setField(sessionService, "questionShortAnswerKeyRepository", saKeyRepo);

        inProgressSession.setStatus(SessionStatus.SUBMITTED);
        Question saQ = Question.builder()
                .id(QUESTION_ID).questionCode("SA-KEY").questionType(QuestionType.SHORT_ANSWER)
                .explanation("From key table").build();
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findAllById(List.of(QUESTION_ID))).thenReturn(List.of(saQ));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(List.of(QUESTION_ID)))
                .thenReturn(List.of());
        when(saKeyRepo.findAllById(List.of(QUESTION_ID)))
                .thenReturn(List.of(com.vsatcompass.api.entity.QuestionShortAnswerKey.builder()
                        .questionId(QUESTION_ID).acceptedAnswers(List.of("3.14")).build()));

        SessionAnswerKeysResponse res = sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID);
        assertThat(res.getQuestions()).hasSize(1);
        assertThat(res.getQuestions().get(0).getCorrectShortAnswer()).isEqualTo("3.14");
    }

    @Test
    @DisplayName("P1-1: TRUE_FALSE strict boolean parsing does not award credit for blank or garbage tokens")
    void submitAnswer_trueFalseRejectsBlankAndGarbageTokens() {
        Question tfQ = Question.builder()
                .id(QUESTION_ID).questionCode("TF-STRICT").questionType(QuestionType.TRUE_FALSE).build();
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(tfQ));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(
                        QuestionOption.builder().id(1L).questionId(QUESTION_ID).optionLabel("a").isCorrect(false).displayOrder(1).build(),
                        QuestionOption.builder().id(2L).questionId(QUESTION_ID).optionLabel("b").isCorrect(false).displayOrder(2).build()
                ));
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID)).thenReturn(Optional.empty());
        when(sessionAnswerRepository.save(any(SessionAnswer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        req.setAnswerPayload(Map.of("a", "", "b", "garbage_value"));

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> ansCap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(ansCap.capture());
        assertThat(ansCap.getValue().getCorrectSubitems()).isZero();
        assertThat(ansCap.getValue().getRawPointsAwarded()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("P1-1: serverSubmit rejects submission past deadline+grace and clientSubmit rejects empty exam")
    void submit_enforcesServerDeadlineAndNonEmptyExam() {
        inProgressSession.setDeadlineAt(OffsetDateTime.now().minusMinutes(5));
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.serverSubmit(USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));

        inProgressSession.setDeadlineAt(OffsetDateTime.now().plusMinutes(30));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID)).thenReturn(List.of());
        SessionRequest.ClientSubmit emptySubmit = new SessionRequest.ClientSubmit();
        emptySubmit.setAnswers(List.of());

        assertThatThrownBy(() -> sessionService.clientSubmit(USER_ID, SESSION_ID, emptySubmit))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("P1-1 & P2-4: recordViolation evicts leaderboard cache ONLY on auto-submit (violation 3)")
    void recordViolation_evictsLeaderboardOnlyOnAutoSubmit() {
        org.springframework.cache.CacheManager cacheManager = org.mockito.Mockito.mock(org.springframework.cache.CacheManager.class);
        org.springframework.cache.Cache lbCache = org.mockito.Mockito.mock(org.springframework.cache.Cache.class);
        when(cacheManager.getCache("leaderboard")).thenReturn(lbCache);
        ReflectionTestUtils.setField(sessionService, "cacheManager", cacheManager);

        inProgressSession.setViolationCount(0);
        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.RecordViolation req = new SessionRequest.RecordViolation();
        req.setViolationType("TAB_SWITCH");

        // Violation 1 & 2: no cache eviction
        sessionService.recordViolation(USER_ID, SESSION_ID, req);
        sessionService.recordViolation(USER_ID, SESSION_ID, req);
        verify(lbCache, never()).clear();

        // Violation 3: auto-submit triggers leaderboard eviction
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of());

        SessionResponse.ViolationResult v3 = sessionService.recordViolation(USER_ID, SESSION_ID, req);
        assertThat(v3.getAutoSubmitted()).isTrue();
        verify(lbCache).clear();
    }

    @Test
    @DisplayName("P1-1: reorderMcqOptions preserves imageUrl on shuffled variant options")
    void getQuestionForSession_variantReorderPreservesOptionImageUrl() {
        com.vsatcompass.api.repository.ExamVariantQuestionRepository variantQuestionRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.ExamVariantQuestionRepository.class);
        ReflectionTestUtils.setField(sessionService, "examVariantQuestionRepository", variantQuestionRepo);

        inProgressSession.setVariantId(77L);
        ExamQuestion eq = examQuestion(QUESTION_ID, 1);
        com.vsatcompass.api.entity.ExamVariantQuestion vq = com.vsatcompass.api.entity.ExamVariantQuestion.builder()
                .id(1L).variantId(77L).examQuestionId(eq.getId()).questionOrder(1)
                .optionOrder(List.of(302L, 301L))
                .build();
        QuestionOption opt1 = QuestionOption.builder()
                .id(301L).questionId(QUESTION_ID).optionLabel("A").optionText("First")
                .imageUrl("https://cdn.vsatcompass.vn/opt1.png").isCorrect(true).displayOrder(1).build();
        QuestionOption opt2 = QuestionOption.builder()
                .id(302L).questionId(QUESTION_ID).optionLabel("B").optionText("Second")
                .imageUrl("https://cdn.vsatcompass.vn/opt2.png").isCorrect(false).displayOrder(2).build();

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(eq));
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(question(QUESTION_ID, "Exp")));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(opt1, opt2));
        when(variantQuestionRepo.findByVariantIdAndExamQuestionId(77L, eq.getId())).thenReturn(Optional.of(vq));

        SessionQuestionContentResponse res = sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID);
        assertThat(res.getOptions()).hasSize(2);
        assertThat(res.getOptions().get(0).getId()).isEqualTo(302L);
        assertThat(res.getOptions().get(0).getOptionLabel()).isEqualTo("A");
        assertThat(res.getOptions().get(0).getImageUrl()).isEqualTo("https://cdn.vsatcompass.vn/opt2.png");
        assertThat(res.getOptions().get(1).getId()).isEqualTo(301L);
        assertThat(res.getOptions().get(1).getOptionLabel()).isEqualTo("B");
        assertThat(res.getOptions().get(1).getImageUrl()).isEqualTo("https://cdn.vsatcompass.vn/opt1.png");
    }

    @Test
    @DisplayName("P2-4: startSession accepts and sanitizes deviceType")
    void startSession_sanitizesDeviceType() {
        SessionRequest.StartSession req = startReq(EXAM_ID, "PRACTICE", 10);
        req.setDeviceType("  web ");
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> {
            ExamSession s = inv.getArgument(0);
            s.setId(901L);
            return s;
        });
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID)).thenReturn(List.of());

        sessionService.startSession(USER_ID, req);
        ArgumentCaptor<ExamSession> cap = ArgumentCaptor.forClass(ExamSession.class);
        verify(examSessionRepository).save(cap.capture());
        assertThat(cap.getValue().getDeviceType()).isEqualTo("WEB");
    }

    @Test
    @DisplayName("P2-7: TRUE_FALSE numeric boolean parsing accepts exact 0/1 and rejects fractional numbers like 0.5 or 1.9")
    void submitAnswer_trueFalseRejectsFractionalNumbers() {
        Question tfQ = Question.builder()
                .id(QUESTION_ID).questionCode("TF-FRAC").questionType(QuestionType.TRUE_FALSE).build();
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdAndQuestionId(EXAM_ID, QUESTION_ID))
                .thenReturn(Optional.of(examQuestion(QUESTION_ID, 1)));
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(tfQ));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(QUESTION_ID))
                .thenReturn(List.of(
                        QuestionOption.builder().id(1L).questionId(QUESTION_ID).optionLabel("a").isCorrect(false).displayOrder(1).build(),
                        QuestionOption.builder().id(2L).questionId(QUESTION_ID).optionLabel("b").isCorrect(true).displayOrder(2).build(),
                        QuestionOption.builder().id(3L).questionId(QUESTION_ID).optionLabel("c").isCorrect(false).displayOrder(3).build(),
                        QuestionOption.builder().id(4L).questionId(QUESTION_ID).optionLabel("d").isCorrect(true).displayOrder(4).build()
                ));
        when(sessionAnswerRepository.findBySessionIdAndQuestionId(SESSION_ID, QUESTION_ID)).thenReturn(Optional.empty());
        when(sessionAnswerRepository.save(any(SessionAnswer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sessionAnswerRepository.countBySessionId(SESSION_ID)).thenReturn(1L);
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.SubmitAnswer req = new SessionRequest.SubmitAnswer();
        req.setQuestionId(QUESTION_ID);
        // a=0.5 (invalid -> ignored), b=1.9 (invalid -> ignored), c=0.0 (exact 0 -> false -> matches), d=1 (exact 1 -> true -> matches)
        req.setAnswerPayload(Map.of("a", 0.5, "b", 1.9, "c", 0.0, "d", 1));

        sessionService.submitAnswer(USER_ID, SESSION_ID, req);

        ArgumentCaptor<SessionAnswer> ansCap = ArgumentCaptor.forClass(SessionAnswer.class);
        verify(sessionAnswerRepository).save(ansCap.capture());
        assertThat(ansCap.getValue().getCorrectSubitems()).isEqualTo(2);
    }

    @Test
    @DisplayName("P1-1: finalizeTimedOutSession preserves allowOffline=true session within 24h sync grace and times out after 24h")
    void finalizeTimedOutSession_respectsAllowOffline24hGrace() {
        com.vsatcompass.api.entity.ExamWindow offlineWindow = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(88L)
                .examId(EXAM_ID)
                .allowOffline(true)
                .endAt(OffsetDateTime.now().minusMinutes(5))
                .build();
        inProgressSession.setExamWindowId(88L);
        inProgressSession.setDeadlineAt(OffsetDateTime.now().minusMinutes(5));

        when(examSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examWindowRepository.findById(88L)).thenReturn(Optional.of(offlineWindow));

        // 5 minutes past deadline/endAt: MUST NOT be killed because allowOffline=true grants 24h sync grace
        boolean killedAt5Min = sessionService.finalizeTimedOutSession(SESSION_ID);
        assertThat(killedAt5Min).isFalse();
        assertThat(inProgressSession.getStatus()).isEqualTo(SessionStatus.IN_PROGRESS);
        verify(examSessionRepository, never()).save(any());

        // 25 hours past endAt: MUST be finalized as TIMED_OUT
        offlineWindow.setEndAt(OffsetDateTime.now().minusHours(25));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(sessionAnswerRepository.findBySessionId(SESSION_ID)).thenReturn(List.of());
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        boolean killedAt25Hours = sessionService.finalizeTimedOutSession(SESSION_ID);
        assertThat(killedAt25Hours).isTrue();
        assertThat(inProgressSession.getStatus()).isEqualTo(SessionStatus.TIMED_OUT);
    }

    @Test
    @DisplayName("P2-3: clientSubmit with allowOffline=true and null endAt falls back to deadlineAt + 24h")
    void clientSubmit_allowOfflineNullEndAt_fallsBackToDeadlinePlus24h() {
        com.vsatcompass.api.entity.ExamWindow openEndedOfflineWindow = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(89L)
                .examId(EXAM_ID)
                .allowOffline(true)
                .endAt(null)
                .build();

        inProgressSession.setExamWindowId(89L);
        inProgressSession.setDeadlineAt(OffsetDateTime.now().minusHours(25));
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examWindowRepository.findById(89L)).thenReturn(Optional.of(openEndedOfflineWindow));

        SessionRequest.ClientSubmit req = new SessionRequest.ClientSubmit();
        req.setAnswers(List.of());

        assertThatThrownBy(() -> sessionService.clientSubmit(USER_ID, SESSION_ID, req))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getMessage()).contains("offline");
                });

        // Within 24h of deadlineAt (e.g. 2h past deadline), offline sync succeeds
        inProgressSession.setDeadlineAt(OffsetDateTime.now().minusHours(2));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(QUESTION_ID, 1)));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionResponse.SessionInfo synced = sessionService.clientSubmit(USER_ID, SESSION_ID, req);
        assertThat(synced.getStatus()).isEqualTo("SUBMITTED");
    }

    @Test
    @DisplayName("P2-6: clientSubmit does not trigger fallback findById per legacy SHORT_ANSWER question missing short_answer_keys row")
    void clientSubmit_legacyShortAnswerWithoutKeyRow_avoidsFallbackFindById() {
        com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository saRepo =
                org.mockito.Mockito.mock(com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository.class);
        ReflectionTestUtils.setField(sessionService, "questionShortAnswerKeyRepository", saRepo);

        Question legacySa = Question.builder()
                .id(SECOND_QUESTION_ID)
                .questionType(QuestionType.SHORT_ANSWER)
                .build();
        QuestionOption legacyOpt = QuestionOption.builder()
                .id(401L)
                .questionId(SECOND_QUESTION_ID)
                .optionLabel("Đáp án")
                .optionText("42")
                .isCorrect(true)
                .displayOrder(1)
                .build();

        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(EXAM_ID))
                .thenReturn(List.of(examQuestion(SECOND_QUESTION_ID, 1)));
        when(questionRepository.findAllById(anyCollection())).thenReturn(List.of(legacySa));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(anyCollection()))
                .thenReturn(List.of(legacyOpt));
        when(saRepo.findAllById(anyCollection())).thenReturn(List.of());
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionRequest.ClientSubmit req = new SessionRequest.ClientSubmit();
        SessionRequest.ClientSubmit.ClientSubmitAnswer ans = new SessionRequest.ClientSubmit.ClientSubmitAnswer();
        ans.setQuestionId(SECOND_QUESTION_ID);
        ans.setAnswerPayload(Map.of("value", "42"));
        req.setAnswers(List.of(ans));
        req.setTimeSpentSeconds(30);

        SessionResponse.SessionInfo info = sessionService.clientSubmit(USER_ID, SESSION_ID, req);

        assertThat(info.getCorrectCount()).isEqualTo(1);
        assertThat(info.getRawScore()).isEqualByComparingTo("6.0");
        verify(saRepo).findAllById(List.of(SECOND_QUESTION_ID));
        verify(saRepo, never()).findById(any());
    }

    private void assertQuestionContentStatusRejected(SessionStatus status) {
        inProgressSession.setStatus(status);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.getQuestionForSession(SESSION_ID, QUESTION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(any());
    }

    private void assertAnswerKeysStatusRejected(SessionStatus status) {
        inProgressSession.setStatus(status);
        when(examSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(inProgressSession));

        assertThatThrownBy(() -> sessionService.getAnswerKeysForSession(SESSION_ID, USER_ID))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BAD_REQUEST");
                });

        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(any());
    }

    private ExamQuestion examQuestion(Long questionId, Integer questionOrder) {
        return ExamQuestion.builder()
                .id(questionId + 1000)
                .examId(EXAM_ID)
                .questionId(questionId)
                .questionOrder(questionOrder)
                .build();
    }

    private Question question(Long questionId, String explanation) {
        return Question.builder()
                .id(questionId)
                .questionCode("Q-" + questionId)
                .subjectId(1L)
                .topicId(2L)
                .difficulty(Difficulty.MEDIUM)
                .questionType(QuestionType.SINGLE_CHOICE)
                .questionText("Question text " + questionId)
                .explanation(explanation)
                .status(com.vsatcompass.api.entity.enums.QuestionStatus.APPROVED)
                .version(1)
                .createdBy(3L)
                .build();
    }

    private QuestionOption option(Long id, Long questionId, boolean correct, Integer displayOrder) {
        return QuestionOption.builder()
                .id(id)
                .questionId(questionId)
                .optionLabel(String.valueOf(displayOrder))
                .optionText("Option " + displayOrder)
                .isCorrect(correct)
                .displayOrder(displayOrder)
                .build();
    }
}
