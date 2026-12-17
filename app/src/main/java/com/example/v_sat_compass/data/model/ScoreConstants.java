package com.example.v_sat_compass.data.model;

/** Hằng số điểm số V-SAT dùng chung toàn app (thang 150 điểm / môn theo chuẩn V-SAT 2026). */
public final class ScoreConstants {

    private ScoreConstants() {}

    /** Thang điểm tối đa V-SAT cho mỗi môn thi (150 điểm). */
    public static final int VSAT_MAX_SCORE = 150;

    /** Hệ số chuyển đổi từ phần trăm (0–100) sang thang V-SAT 150 (150 / 100 = 1.5). */
    public static final double PERCENT_TO_VSAT = VSAT_MAX_SCORE / 100.0;

    /** Ngưỡng chủ đề "cần cải thiện" (dưới 60%). */
    public static final int WEAK_TOPIC_THRESHOLD_PERCENT = 60;

    /** Quy đổi điểm phần trăm (0–100) sang điểm thang V-SAT 150. */
    public static int toVsatScore(double scorePercent) {
        double clamped = Math.max(0.0, Math.min(100.0, scorePercent));
        return (int) Math.round(clamped * PERCENT_TO_VSAT);
    }

    /**
     * Ưu tiên dùng rawScore từ máy chủ khi có; nếu không có thì quy đổi từ scorePercent sang thang 150.
     */
    public static int resolveRawScore(Double rawScore, Double maxRawScore, double scorePercent) {
        if (rawScore != null && !rawScore.isNaN() && !rawScore.isInfinite()) {
            int max = resolveMaxScore(maxRawScore);
            return Math.max(0, Math.min(max, (int) Math.round(rawScore)));
        }
        return toVsatScore(scorePercent);
    }

    /** Trả về điểm tối đa của đề thi (ưu tiên maxRawScore từ máy chủ, mặc định 150). */
    public static int resolveMaxScore(Double maxRawScore) {
        if (maxRawScore != null && !maxRawScore.isNaN() && !maxRawScore.isInfinite() && maxRawScore > 0.0) {
            return (int) Math.round(maxRawScore);
        }
        return VSAT_MAX_SCORE;
    }
}
