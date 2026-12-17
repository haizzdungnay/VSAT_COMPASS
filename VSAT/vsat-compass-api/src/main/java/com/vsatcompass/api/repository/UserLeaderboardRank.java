package com.vsatcompass.api.repository;

import java.math.BigDecimal;

/**
 * Projection for a single user's leaderboard standing (including 1-based rank).
 */
public interface UserLeaderboardRank {
    Long getUserId();
    String getFullName();
    String getAvatarUrl();
    BigDecimal getTotalScore();
    Long getExamCount();
    Integer getRank();
}
