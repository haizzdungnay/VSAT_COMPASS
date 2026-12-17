package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.response.LeaderboardEntryResponse;
import com.vsatcompass.api.dto.response.LeaderboardMeResponse;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.UserLeaderboardRank;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.repository.UserScoreAggregate;
import com.vsatcompass.api.service.LeaderboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LeaderboardServiceImpl implements LeaderboardService {

    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 100;

    private final ExamSessionRepository examSessionRepository;
    private final UserRepository userRepository;

    @Override
    @Cacheable(value = "leaderboard", key = "'top:' + T(java.lang.Math).max(1, T(java.lang.Math).min(#limit, 100))")
    public List<LeaderboardEntryResponse> getTop(int limit) {
        int boundedLimit = clampLimit(limit);
        return buildRankedLeaderboard(examSessionRepository.aggregateScoresByUser(boundedLimit), boundedLimit);
    }

    @Override
    @Cacheable(value = "leaderboard", key = "'subject:' + (#subjectId != null ? #subjectId : 'all') + ':' + T(java.lang.Math).max(1, T(java.lang.Math).min(#limit, 100))")
    public List<LeaderboardEntryResponse> getSubjectLeaderboard(Long subjectId, int limit) {
        int boundedLimit = clampLimit(limit);
        if (subjectId == null) {
            return buildRankedLeaderboard(examSessionRepository.aggregateScoresByUser(boundedLimit), boundedLimit);
        }
        return buildRankedLeaderboard(
                examSessionRepository.aggregateScoresByUserAndSubject(subjectId, boundedLimit),
                boundedLimit
        );
    }

    private List<LeaderboardEntryResponse> buildRankedLeaderboard(
            List<UserScoreAggregate> aggregates,
            int boundedLimit
    ) {
        if (aggregates == null || aggregates.isEmpty()) {
            return List.of();
        }

        int size = Math.min(aggregates.size(), boundedLimit);
        List<LeaderboardEntryResponse> withRank = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            UserScoreAggregate agg = aggregates.get(i);
            if (agg == null) {
                continue;
            }
            withRank.add(LeaderboardEntryResponse.builder()
                    .rank(withRank.size() + 1)
                    .userId(agg.getUserId())
                    .displayName(agg.getFullName())
                    .avatarUrl(agg.getAvatarUrl())
                    .totalScore(roundScore(agg.getTotalScore()))
                    .examCount(agg.getExamCount() != null ? agg.getExamCount() : 0L)
                    .build());
        }
        return withRank;
    }

    @Override
    public LeaderboardMeResponse getMe(Long userId) {
        User user = requireUser(userId);
        boolean optedIn = Boolean.TRUE.equals(user.getLeaderboardOptIn());
        LeaderboardEntryResponse ownEntry = null;
        if (optedIn && user.getStatus() == UserStatus.ACTIVE) {
            Optional<UserLeaderboardRank> rankOpt = examSessionRepository.findUserLeaderboardRank(userId);
            if (rankOpt != null && rankOpt.isPresent()) {
                UserLeaderboardRank r = rankOpt.get();
                int resolvedRank = (r.getRank() != null && r.getRank() > 0) ? r.getRank() : 1;
                ownEntry = LeaderboardEntryResponse.builder()
                        .rank(resolvedRank)
                        .userId(user.getId())
                        .displayName(r.getFullName() != null ? r.getFullName() : user.getFullName())
                        .avatarUrl(r.getAvatarUrl() != null ? r.getAvatarUrl() : user.getAvatarUrl())
                        .totalScore(roundScore(r.getTotalScore()))
                        .examCount(r.getExamCount() != null ? r.getExamCount() : 0L)
                        .build();
            }
        }
        return LeaderboardMeResponse.builder()
                .optIn(optedIn)
                .ownEntry(ownEntry)
                .build();
    }

    @Override
    @Transactional
    @CacheEvict(value = "leaderboard", allEntries = true)
    public LeaderboardMeResponse setOptIn(Long userId, boolean optIn) {
        User user = requireUser(userId);
        user.setLeaderboardOptIn(optIn);
        userRepository.saveAndFlush(user);
        return getMe(userId);
    }

    private User requireUser(Long userId) {
        if (userId == null) {
            throw AppException.authUnauthorized();
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> AppException.notFound("User", userId));
    }

    static int clampLimit(int limit) {
        return Math.max(MIN_LIMIT, Math.min(limit, MAX_LIMIT));
    }

    static long roundScore(BigDecimal total) {
        if (total == null) {
            return 0L;
        }
        return total.setScale(0, RoundingMode.HALF_UP).longValue();
    }
}
