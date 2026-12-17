package com.vsatcompass.api.repository;

import java.math.BigDecimal;

/**
 * F9 — projection for the per-user leaderboard aggregate (anti-farm deduplicated per exam).
 */
public interface UserScoreAggregate {
    Long getUserId();
    String getFullName();
    String getAvatarUrl();
    BigDecimal getTotalScore();
    Long getExamCount();
}
