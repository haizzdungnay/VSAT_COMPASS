package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.response.LeaderboardEntryResponse;
import com.vsatcompass.api.dto.response.LeaderboardMeResponse;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.UserRole;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.UserLeaderboardRank;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.repository.UserScoreAggregate;
import com.vsatcompass.api.service.impl.LeaderboardServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("LeaderboardService - F9 opt-in anti-farm leaderboard")
class LeaderboardServiceTest {

    @Mock ExamSessionRepository examSessionRepository;
    @Mock UserRepository userRepository;

    @InjectMocks LeaderboardServiceImpl leaderboardService;

    @Test
    @DisplayName("getTop: returns DB-sorted & DB-limited entries without findAllById and stamps 1-based rank")
    void getTop_returnsDbSortedEntriesWithRankAndRounding() {
        when(examSessionRepository.aggregateScoresByUser(20)).thenReturn(List.of(
                aggregate(1L, "Alpha", "https://cdn.example/a.png", "899.6", 3),
                aggregate(2L, "Beta", null, "750.4", 2)
        ));

        List<LeaderboardEntryResponse> result = leaderboardService.getTop(20);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getUserId()).isEqualTo(1L);
        assertThat(result.get(0).getRank()).isEqualTo(1);
        assertThat(result.get(0).getTotalScore()).isEqualTo(900L); // HALF_UP rounding
        assertThat(result.get(0).getDisplayName()).isEqualTo("Alpha");
        assertThat(result.get(0).getAvatarUrl()).isEqualTo("https://cdn.example/a.png");
        assertThat(result.get(0).getExamCount()).isEqualTo(3L);
        assertThat(result.get(1).getUserId()).isEqualTo(2L);
        assertThat(result.get(1).getRank()).isEqualTo(2);
        assertThat(result.get(1).getTotalScore()).isEqualTo(750L);
        verify(userRepository, never()).findAllById(any());
    }

    @Test
    @DisplayName("getTop: clamps limit to [1, 100] before calling repository")
    void getTop_clampsLimit() {
        when(examSessionRepository.aggregateScoresByUser(100)).thenReturn(List.of());
        when(examSessionRepository.aggregateScoresByUser(1)).thenReturn(List.of());

        leaderboardService.getTop(9999);
        leaderboardService.getTop(-5);

        verify(examSessionRepository).aggregateScoresByUser(100);
        verify(examSessionRepository).aggregateScoresByUser(1);
    }

    @Test
    @DisplayName("getTop: empty aggregates returns empty list")
    void getTop_noSubmissions_returnsEmpty() {
        when(examSessionRepository.aggregateScoresByUser(20)).thenReturn(List.of());
        List<LeaderboardEntryResponse> result = leaderboardService.getTop(20);
        assertThat(result).isEmpty();
        verify(userRepository, never()).findAllById(any());
    }

    @Test
    @DisplayName("getSubjectLeaderboard: filters by subjectId and passes clamped limit to DB")
    void getSubjectLeaderboard_filtersBySubjectAndLimit() {
        when(examSessionRepository.aggregateScoresByUserAndSubject(10L, 20)).thenReturn(List.of(
                aggregate(1L, "Alpha", null, "900", 3),
                aggregate(2L, "Beta", null, "750", 2)
        ));

        List<LeaderboardEntryResponse> result = leaderboardService.getSubjectLeaderboard(10L, 20);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getRank()).isEqualTo(1);
        assertThat(result.get(0).getTotalScore()).isEqualTo(900L);
        assertThat(result.get(1).getRank()).isEqualTo(2);
        assertThat(result.get(1).getTotalScore()).isEqualTo(750L);
        verify(examSessionRepository).aggregateScoresByUserAndSubject(10L, 20);
        verify(userRepository, never()).findAllById(any());
    }

    @Test
    @DisplayName("getSubjectLeaderboard: no submissions returns empty list")
    void getSubjectLeaderboard_noSubmissions_returnsEmpty() {
        when(examSessionRepository.aggregateScoresByUserAndSubject(99L, 20))
                .thenReturn(List.of());

        List<LeaderboardEntryResponse> result = leaderboardService.getSubjectLeaderboard(99L, 20);

        assertThat(result).isEmpty();
        verify(userRepository, never()).findAllById(any());
    }

    @Test
    @DisplayName("getSubjectLeaderboard: subjectId=null falls back to overall aggregate")
    void getSubjectLeaderboard_nullSubjectId_fallsBackToGetTop() {
        when(examSessionRepository.aggregateScoresByUser(10)).thenReturn(List.of(
                aggregate(1L, "Alpha", null, "500", 1)
        ));

        List<LeaderboardEntryResponse> result = leaderboardService.getSubjectLeaderboard(null, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getUserId()).isEqualTo(1L);
        verify(examSessionRepository).aggregateScoresByUser(10);
        verify(examSessionRepository, never()).aggregateScoresByUserAndSubject(any(), anyInt());
    }

    @Test
    @DisplayName("getMe: opt-in true with score returns ownEntry with real non-zero rank from single-user query")
    void getMe_optInWithScore_returnsOwnEntryWithRealRank() {
        User me = user(42L, "Me", true);
        when(userRepository.findById(42L)).thenReturn(Optional.of(me));
        when(examSessionRepository.findUserLeaderboardRank(42L)).thenReturn(Optional.of(
                ranked(42L, "Me", null, "850.5", 2, 7)
        ));

        LeaderboardMeResponse result = leaderboardService.getMe(42L);

        assertThat(result.isOptIn()).isTrue();
        assertThat(result.getOwnEntry()).isNotNull();
        assertThat(result.getOwnEntry().getUserId()).isEqualTo(42L);
        assertThat(result.getOwnEntry().getRank()).isEqualTo(7);
        assertThat(result.getOwnEntry().getDisplayName()).isEqualTo("Me");
        assertThat(result.getOwnEntry().getTotalScore()).isEqualTo(851L);
        verify(examSessionRepository, never()).aggregateScoresByUser(anyInt());
    }

    @Test
    @DisplayName("getMe: opt-in false skips rank query and returns ownEntry=null")
    void getMe_optOut_returnsNoOwnEntry() {
        User me = user(42L, "Me", false);
        when(userRepository.findById(42L)).thenReturn(Optional.of(me));

        LeaderboardMeResponse result = leaderboardService.getMe(42L);

        assertThat(result.isOptIn()).isFalse();
        assertThat(result.getOwnEntry()).isNull();
        verify(examSessionRepository, never()).findUserLeaderboardRank(anyLong());
        verify(examSessionRepository, never()).aggregateScoresByUser(anyInt());
    }

    @Test
    @DisplayName("setOptIn: persists via saveAndFlush and returns updated state")
    void setOptIn_persistsAndReturns() {
        User me = user(42L, "Me", false);
        when(userRepository.findById(42L)).thenReturn(Optional.of(me));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examSessionRepository.findUserLeaderboardRank(42L)).thenReturn(Optional.empty());

        LeaderboardMeResponse result = leaderboardService.setOptIn(42L, true);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getLeaderboardOptIn()).isTrue();
        assertThat(result.isOptIn()).isTrue();
    }

    @Test
    @DisplayName("getMe: null userId -> 401")
    void getMe_nullUserId_throwsUnauthorized() {
        assertThatThrownBy(() -> leaderboardService.getMe(null))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                });
        verify(userRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("getMe: missing user -> 404")
    void getMe_missingUser_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> leaderboardService.getMe(99L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });
    }

    // ── helpers ──

    private User user(Long id, String fullName, boolean optIn) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-18T00:00:00Z");
        return User.builder()
                .id(id)
                .email("u" + id + "@vsat.test")
                .passwordHash("x")
                .fullName(fullName)
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .leaderboardOptIn(optIn)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private UserScoreAggregate aggregate(Long userId, String fullName, String avatarUrl, String total, long examCount) {
        return new UserScoreAggregate() {
            @Override public Long getUserId() { return userId; }
            @Override public String getFullName() { return fullName; }
            @Override public String getAvatarUrl() { return avatarUrl; }
            @Override public BigDecimal getTotalScore() { return new BigDecimal(total); }
            @Override public Long getExamCount() { return examCount; }
        };
    }

    private UserLeaderboardRank ranked(Long userId, String fullName, String avatarUrl, String total, long examCount, int rank) {
        return new UserLeaderboardRank() {
            @Override public Long getUserId() { return userId; }
            @Override public String getFullName() { return fullName; }
            @Override public String getAvatarUrl() { return avatarUrl; }
            @Override public BigDecimal getTotalScore() { return new BigDecimal(total); }
            @Override public Long getExamCount() { return examCount; }
            @Override public Integer getRank() { return rank; }
        };
    }
}
