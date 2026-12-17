package com.vsatcompass.api.service;

import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.ExamSession;
import com.vsatcompass.api.entity.SessionAnswer;
import com.vsatcompass.api.entity.enums.SessionMode;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.SessionAnswerRepository;
import com.vsatcompass.api.service.impl.SessionServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SessionTimeoutService & finalizeTimedOutSession — P1-3 auto-timeout scheduler")
class SessionTimeoutServiceTest {

    @Mock ExamSessionRepository examSessionRepository;
    @Mock ExamQuestionRepository examQuestionRepository;
    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock SessionAnswerRepository sessionAnswerRepository;
    @Mock QuestionGroupRepository questionGroupRepository;
    @Mock ExamWindowRepository examWindowRepository;

    @InjectMocks SessionServiceImpl sessionService;

    @Test
    @DisplayName("SessionTimeoutService processes expired batch and isolates per-session exceptions")
    void finalizeExpiredSessions_isolatesErrorsAcrossBatch() {
        SessionService mockSessionService = mock(SessionService.class);
        SessionTimeoutService scheduler = new SessionTimeoutService(examSessionRepository, mockSessionService);

        when(examSessionRepository.findExpiredInProgressSessionIds(
                any(OffsetDateTime.class), any(OffsetDateTime.class), eq(PageRequest.of(0, 200))))
                .thenReturn(List.of(101L, 102L, 103L));
        when(mockSessionService.finalizeTimedOutSession(101L)).thenReturn(true);
        when(mockSessionService.finalizeTimedOutSession(102L)).thenThrow(new RuntimeException("Simulated lock failure"));
        when(mockSessionService.finalizeTimedOutSession(103L)).thenReturn(true);

        scheduler.finalizeExpiredSessions();

        verify(mockSessionService).finalizeTimedOutSession(101L);
        verify(mockSessionService).finalizeTimedOutSession(102L);
        verify(mockSessionService).finalizeTimedOutSession(103L);
    }

    @Test
    @DisplayName("finalizeTimedOutSession transitions expired IN_PROGRESS session to TIMED_OUT with server score and evicts leaderboard")
    void finalizeTimedOutSession_scoresAndMarksTimedOut() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache lbCache = mock(Cache.class);
        when(cacheManager.getCache("leaderboard")).thenReturn(lbCache);
        ReflectionTestUtils.setField(sessionService, "cacheManager", cacheManager);

        ExamSession expired = ExamSession.builder()
                .id(501L)
                .userId(12L)
                .examId(20L)
                .mode(SessionMode.MOCK_EXAM)
                .status(SessionStatus.IN_PROGRESS)
                .startedAt(OffsetDateTime.now().minusMinutes(95))
                .deadlineAt(OffsetDateTime.now().minusMinutes(5))
                .totalQuestions(2)
                .build();

        ExamQuestion eq1 = ExamQuestion.builder().examId(20L).questionId(1L).questionOrder(1).maxRawScore(new BigDecimal("6.00")).build();
        ExamQuestion eq2 = ExamQuestion.builder().examId(20L).questionId(2L).questionOrder(2).maxRawScore(new BigDecimal("6.00")).build();
        SessionAnswer ans1 = SessionAnswer.builder()
                .sessionId(501L).questionId(1L).isCorrect(true).rawPointsAwarded(new BigDecimal("6.00")).build();

        when(examSessionRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(expired));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(20L)).thenReturn(List.of(eq1, eq2));
        when(sessionAnswerRepository.findBySessionId(501L)).thenReturn(List.of(ans1));
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        boolean finalized = sessionService.finalizeTimedOutSession(501L);

        assertThat(finalized).isTrue();
        assertThat(expired.getStatus()).isEqualTo(SessionStatus.TIMED_OUT);
        assertThat(expired.getRawScore()).isEqualByComparingTo("6.00");
        assertThat(expired.getMaxRawScore()).isEqualByComparingTo("12.00");
        assertThat(expired.getCorrectCount()).isEqualTo(1);
        assertThat(expired.getSubmittedAt()).isNotNull();
        verify(lbCache).clear();
    }

    @Test
    @DisplayName("finalizeTimedOutSession skips sessions that are already submitted or have not passed deadline")
    void finalizeTimedOutSession_skipsAlreadySubmittedOrNotExpired() {
        ExamSession alreadyDone = ExamSession.builder()
                .id(502L).userId(12L).examId(20L).status(SessionStatus.SUBMITTED).build();
        when(examSessionRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(alreadyDone));
        assertThat(sessionService.finalizeTimedOutSession(502L)).isFalse();

        ExamSession active = ExamSession.builder()
                .id(503L).userId(12L).examId(20L).status(SessionStatus.IN_PROGRESS)
                .deadlineAt(OffsetDateTime.now().plusMinutes(30)).build();
        when(examSessionRepository.findByIdForUpdate(503L)).thenReturn(Optional.of(active));
        assertThat(sessionService.finalizeTimedOutSession(503L)).isFalse();

        verify(examSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("P1-1: allowOffline=true session is NOT timed out at +5 min, and IS timed out after +24h offline sync grace")
    void finalizeTimedOutSession_respectsAllowOffline24hGrace() {
        com.vsatcompass.api.entity.ExamWindow offlineWindow = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(77L)
                .examId(20L)
                .allowOffline(true)
                .endAt(OffsetDateTime.now().minusMinutes(5))
                .build();

        ExamSession recentOffline = ExamSession.builder()
                .id(601L)
                .userId(12L)
                .examId(20L)
                .examWindowId(77L)
                .mode(SessionMode.MOCK_EXAM)
                .status(SessionStatus.IN_PROGRESS)
                .startedAt(OffsetDateTime.now().minusMinutes(95))
                .deadlineAt(OffsetDateTime.now().minusMinutes(5))
                .totalQuestions(2)
                .build();

        when(examSessionRepository.findByIdForUpdate(601L)).thenReturn(Optional.of(recentOffline));
        when(examWindowRepository.findById(77L)).thenReturn(Optional.of(offlineWindow));

        assertThat(sessionService.finalizeTimedOutSession(601L)).isFalse();
        assertThat(recentOffline.getStatus()).isEqualTo(SessionStatus.IN_PROGRESS);
        verify(examSessionRepository, never()).save(any());

        // After +24h past endAt (e.g. 25h ago), offline sync grace has expired -> finalize to TIMED_OUT
        com.vsatcompass.api.entity.ExamWindow expiredOfflineWindow = com.vsatcompass.api.entity.ExamWindow.builder()
                .id(78L)
                .examId(20L)
                .allowOffline(true)
                .endAt(OffsetDateTime.now().minusHours(25))
                .build();
        ExamSession staleOffline = ExamSession.builder()
                .id(602L)
                .userId(12L)
                .examId(20L)
                .examWindowId(78L)
                .mode(SessionMode.MOCK_EXAM)
                .status(SessionStatus.IN_PROGRESS)
                .startedAt(OffsetDateTime.now().minusHours(27))
                .deadlineAt(OffsetDateTime.now().minusHours(25))
                .totalQuestions(1)
                .build();

        ExamQuestion eq1 = ExamQuestion.builder().examId(20L).questionId(1L).questionOrder(1).maxRawScore(new BigDecimal("6.00")).build();
        when(examSessionRepository.findByIdForUpdate(602L)).thenReturn(Optional.of(staleOffline));
        when(examWindowRepository.findById(78L)).thenReturn(Optional.of(expiredOfflineWindow));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(20L)).thenReturn(List.of(eq1));
        when(sessionAnswerRepository.findBySessionId(602L)).thenReturn(List.of());
        when(examSessionRepository.save(any(ExamSession.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(sessionService.finalizeTimedOutSession(602L)).isTrue();
        assertThat(staleOffline.getStatus()).isEqualTo(SessionStatus.TIMED_OUT);
    }
}
