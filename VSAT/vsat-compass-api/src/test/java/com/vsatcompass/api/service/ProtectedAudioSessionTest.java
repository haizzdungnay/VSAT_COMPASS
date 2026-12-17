package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.SessionRequest;
import com.vsatcompass.api.dto.response.AudioPlayResponse;
import com.vsatcompass.api.dto.response.SessionQuestionContentResponse;
import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.ExamSession;
import com.vsatcompass.api.entity.ExamWindow;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionGroup;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.ExamDeliveryMode;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.entity.enums.ResultReleasePolicy;
import com.vsatcompass.api.entity.enums.SessionMode;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.SessionAnswerRepository;
import com.vsatcompass.api.service.impl.SessionServiceImpl;
import com.vsatcompass.api.service.media.MediaStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProtectedAudioSessionTest — Presigned URL delivery & anti-leakage for exam audio")
class ProtectedAudioSessionTest {

    @Mock
    private ExamSessionRepository examSessionRepository;

    @Mock
    private ExamQuestionRepository examQuestionRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private QuestionOptionRepository questionOptionRepository;

    @Mock
    private QuestionGroupRepository questionGroupRepository;

    @Mock
    private SessionAnswerRepository sessionAnswerRepository;

    @Mock
    private MediaStorageService mediaStorageService;

    @Mock
    private ExamWindowRepository examWindowRepository;

    @InjectMocks
    private SessionServiceImpl sessionService;

    private ExamSession session;
    private QuestionGroup protectedGroup;
    private Question listeningQuestion;
    private ExamQuestion examQuestion;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(sessionService, "mediaStorageService", mediaStorageService);
        ReflectionTestUtils.setField(sessionService, "examWindowRepository", examWindowRepository);

        session = ExamSession.builder()
                .id(100L)
                .userId(1L)
                .examId(10L)
                .mode(SessionMode.MOCK_EXAM)
                .status(SessionStatus.IN_PROGRESS)
                .startedAt(OffsetDateTime.now().minusMinutes(5))
                .deadlineAt(OffsetDateTime.now().plusMinutes(55))
                .audioPlayCounts(new HashMap<>())
                .build();

        protectedGroup = QuestionGroup.builder()
                .id(55L)
                .code("QG-AUDIO-55")
                .subjectId(2L)
                .title("Listening Part 1")
                .audioUrl("https://should-never-leak.example.com/raw.mp3")
                .audioObjectKey("audio/exams/2026/12/part1.mp3")
                .maxPlays(2)
                .build();

        listeningQuestion = Question.builder()
                .id(501L)
                .questionCode("ENG-L-01")
                .subjectId(2L)
                .questionGroupId(55L)
                .difficulty(Difficulty.MEDIUM)
                .questionType(QuestionType.SINGLE_CHOICE)
                .questionText("What does the speaker decide to do?")
                .imageUrl("https://cdn.vsatcompass.vn/images/questions/q501.png")
                .build();

        examQuestion = ExamQuestion.builder()
                .id(1L)
                .examId(10L)
                .questionId(501L)
                .questionOrder(1)
                .build();
    }

    @Test
    @DisplayName("getQuestion hides raw audioUrl and audioObjectKey while marking audioProtected=true")
    void getQuestion_hidesPrivateAudioUrlAndObjectKey() {
        when(examSessionRepository.findById(100L)).thenReturn(Optional.of(session));
        when(examQuestionRepository.findByExamIdAndQuestionId(10L, 501L)).thenReturn(Optional.of(examQuestion));
        when(questionRepository.findById(501L)).thenReturn(Optional.of(listeningQuestion));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(501L))
                .thenReturn(List.of(QuestionOption.builder()
                        .id(901L)
                        .questionId(501L)
                        .optionLabel("A")
                        .optionText("Go home")
                        .imageUrl("https://cdn.vsatcompass.vn/images/questions/optA.png")
                        .isCorrect(true)
                        .displayOrder(1)
                        .build()));
        when(questionGroupRepository.findById(55L)).thenReturn(Optional.of(protectedGroup));

        SessionQuestionContentResponse res = sessionService.getQuestionForSession(100L, 501L, 1L);

        assertThat(res.getImageUrl()).isEqualTo("https://cdn.vsatcompass.vn/images/questions/q501.png");
        assertThat(res.getOptions()).hasSize(1);
        assertThat(res.getOptions().get(0).getImageUrl()).isEqualTo("https://cdn.vsatcompass.vn/images/questions/optA.png");
        assertThat(res.getQuestionGroup()).isNotNull();
        assertThat(res.getQuestionGroup().getAudioProtected()).isTrue();
        assertThat(res.getQuestionGroup().getAudioUrl()).isNull();
        assertThat(res.getQuestionGroup().getAudioObjectKey()).isNull();
        assertThat(res.getQuestionGroup().getMaxPlays()).isEqualTo(2);
    }

    @Test
    @DisplayName("recordAudioPlay normalizes g:{groupId} and q:{questionId} to canonical key so maxPlays cannot be bypassed")
    void recordAudioPlay_canonicalizesGroupAndQuestionKeys() {
        Question secondQuestionInSameGroup = Question.builder()
                .id(502L)
                .questionCode("ENG-L-02")
                .subjectId(2L)
                .questionGroupId(55L)
                .difficulty(Difficulty.MEDIUM)
                .questionType(QuestionType.SINGLE_CHOICE)
                .questionText("Second question in group 55")
                .build();
        ExamQuestion eq2 = ExamQuestion.builder()
                .id(2L)
                .examId(10L)
                .questionId(502L)
                .questionOrder(2)
                .build();

        when(examSessionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(session));
        when(examQuestionRepository.existsByExamIdAndQuestionGroupId(10L, 55L)).thenReturn(true);
        when(examQuestionRepository.existsByExamIdAndQuestionId(10L, 501L)).thenReturn(true);
        when(examQuestionRepository.existsByExamIdAndQuestionId(10L, 502L)).thenReturn(true);
        when(questionRepository.findById(501L)).thenReturn(Optional.of(listeningQuestion));
        when(questionRepository.findById(502L)).thenReturn(Optional.of(secondQuestionInSameGroup));
        when(questionGroupRepository.findById(55L)).thenReturn(Optional.of(protectedGroup));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mediaStorageService.createPresignedGetUrl("audio/exams/2026/12/part1.mp3"))
                .thenReturn(new MediaStorageService.PresignedMediaUrl(
                        "https://r2.example.com/private/audio/exams/2026/12/part1.mp3?X-Amz-Expires=180",
                        180L));

        SessionRequest.RecordAudioPlay reqGroup = new SessionRequest.RecordAudioPlay();
        reqGroup.setAudioKey("g:55");
        AudioPlayResponse play1 = sessionService.recordAudioPlay(100L, 1L, reqGroup);
        assertThat(play1.getAudioKey()).isEqualTo("g:55");
        assertThat(play1.getPlayCount()).isEqualTo(1);

        // Switching to q:501 for the same group shares the same canonical counter
        SessionRequest.RecordAudioPlay reqQ1 = new SessionRequest.RecordAudioPlay();
        reqQ1.setAudioKey("q:501");
        AudioPlayResponse play2 = sessionService.recordAudioPlay(100L, 1L, reqQ1);
        assertThat(play2.getAudioKey()).isEqualTo("g:55");
        assertThat(play2.getPlayCount()).isEqualTo(2);

        // Switching to q:502 (still same group 55) must hit 409 Conflict!
        SessionRequest.RecordAudioPlay reqQ2 = new SessionRequest.RecordAudioPlay();
        reqQ2.setAudioKey("q:502");
        assertThatThrownBy(() -> sessionService.recordAudioPlay(100L, 1L, reqQ2))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(mediaStorageService, times(2)).createPresignedGetUrl("audio/exams/2026/12/part1.mp3");
    }

    @Test
    @DisplayName("getQuestionForSession returns presigned audioUrl on SUBMITTED session only when answersReleased=true")
    void getQuestion_submittedSessionAllowsProtectedAudioWhenAnswersReleased() {
        session.setStatus(SessionStatus.SUBMITTED);
        session.setExamWindowId(77L);
        ExamWindow releasedWindow = ExamWindow.builder()
                .id(77L)
                .mode(ExamDeliveryMode.PRACTICE)
                .resultPolicy(ResultReleasePolicy.IMMEDIATE_FULL)
                .build();

        when(examSessionRepository.findById(100L)).thenReturn(Optional.of(session));
        when(examWindowRepository.findById(77L)).thenReturn(Optional.of(releasedWindow));
        when(examQuestionRepository.findByExamIdAndQuestionId(10L, 501L)).thenReturn(Optional.of(examQuestion));
        when(questionRepository.findById(501L)).thenReturn(Optional.of(listeningQuestion));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(501L))
                .thenReturn(Collections.emptyList());
        when(questionGroupRepository.findById(55L)).thenReturn(Optional.of(protectedGroup));
        when(mediaStorageService.createPresignedGetUrl("audio/exams/2026/12/part1.mp3"))
                .thenReturn(new MediaStorageService.PresignedMediaUrl(
                        "https://r2.example.com/private/audio/exams/2026/12/part1.mp3?X-Amz-Expires=180",
                        180L));

        SessionQuestionContentResponse res = sessionService.getQuestionForSession(100L, 501L, 1L);
        assertThat(res.getQuestionGroup().getAudioProtected()).isTrue();
        assertThat(res.getQuestionGroup().getAudioObjectKey()).isNull();
        assertThat(res.getQuestionGroup().getAudioUrl()).contains("X-Amz-Expires=180");
    }

    @Test
    @DisplayName("recordAudioPlay returns short-lived presigned audioUrl and blocks on exceeding maxPlays with 409")
    void recordAudioPlay_returnsPresignedUrlUntilExhausted() {
        when(examSessionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(session));
        when(examQuestionRepository.existsByExamIdAndQuestionGroupId(10L, 55L)).thenReturn(true);
        when(questionGroupRepository.findById(55L)).thenReturn(Optional.of(protectedGroup));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mediaStorageService.createPresignedGetUrl("audio/exams/2026/12/part1.mp3"))
                .thenReturn(new MediaStorageService.PresignedMediaUrl(
                        "https://r2.example.com/private/audio/exams/2026/12/part1.mp3?X-Amz-Expires=180",
                        180L));

        SessionRequest.RecordAudioPlay req = new SessionRequest.RecordAudioPlay();
        req.setAudioKey("g:55");

        AudioPlayResponse play1 = sessionService.recordAudioPlay(100L, 1L, req);
        assertThat(play1.isAllowed()).isTrue();
        assertThat(play1.getPlayCount()).isEqualTo(1);
        assertThat(play1.getMaxPlays()).isEqualTo(2);
        assertThat(play1.getAudioUrl()).contains("X-Amz-Expires=180");
        assertThat(play1.getExpiresInSeconds()).isEqualTo(180L);

        AudioPlayResponse play2 = sessionService.recordAudioPlay(100L, 1L, req);
        assertThat(play2.getPlayCount()).isEqualTo(2);

        // Third attempt must throw 409 Conflict and must NOT generate another presigned URL
        assertThatThrownBy(() -> sessionService.recordAudioPlay(100L, 1L, req))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(mediaStorageService, times(2)).createPresignedGetUrl("audio/exams/2026/12/part1.mp3");
    }
}
