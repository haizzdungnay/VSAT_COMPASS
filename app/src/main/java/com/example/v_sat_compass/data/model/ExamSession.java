package com.example.v_sat_compass.data.model;

import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.List;

public class ExamSession {
    private Long id;

    @SerializedName(value = "exam_id", alternate = "examId")
    private Long examId;

    @SerializedName(value = "exam_title", alternate = "examTitle")
    private String examTitle;

    private String status;

    @SerializedName(value = "total_questions", alternate = "totalQuestions")
    private int totalQuestions;

    @SerializedName(value = "correct_answers", alternate = "correctCount")
    private int correctAnswers;

    @SerializedName(value = "score_percentage", alternate = "scorePercentage")
    private double scorePercentage;

    @SerializedName(value = "time_spent_seconds", alternate = "timeSpentSeconds")
    private int timeSpentSeconds;

    private List<SessionAnswer> answers;

    @SerializedName("orderedQuestionIds")
    private List<Long> orderedQuestionIds;

    @SerializedName(value = "score", alternate = "final_score")
    private Double score;

    @SerializedName(value = "rawScore", alternate = "raw_score")
    private Double rawScore;

    @SerializedName(value = "maxRawScore", alternate = "max_raw_score")
    private Double maxRawScore;

    @SerializedName(value = "scoreReleased", alternate = "score_released")
    private Boolean scoreReleased;

    @SerializedName(value = "answersReleased", alternate = "answers_released")
    private Boolean answersReleased;

    @SerializedName(value = "resultPolicy", alternate = "result_policy")
    private String resultPolicy;

    @SerializedName(value = "resultAvailableAt", alternate = "result_available_at")
    private String resultAvailableAt;

    @SerializedName(value = "variantId", alternate = "variant_id")
    private Long variantId;

    @SerializedName(value = "variantCode", alternate = "variant_code")
    private String variantCode;

    public Long getId() { return id; }
    public Long getExamId() { return examId; }
    public String getExamTitle() { return examTitle; }
    public String getStatus() { return status; }
    public int getTotalQuestions() { return totalQuestions; }
    public int getCorrectAnswers() { return correctAnswers; }
    public double getScorePercentage() { return scorePercentage; }
    public int getTimeSpentSeconds() { return timeSpentSeconds; }
    public List<SessionAnswer> getAnswers() { return answers; }
    public List<Long> getOrderedQuestionIds() {
        return orderedQuestionIds != null ? orderedQuestionIds : Collections.emptyList();
    }
    public Double getScore() { return score; }
    public Double getRawScore() { return rawScore; }
    public Double getMaxRawScore() { return maxRawScore; }
    public boolean isScoreReleased() {
        return scoreReleased == null || Boolean.TRUE.equals(scoreReleased);
    }
    public boolean isAnswersReleased() {
        return answersReleased == null || Boolean.TRUE.equals(answersReleased);
    }
    public String getResultPolicy() { return resultPolicy; }
    public String getResultAvailableAt() { return resultAvailableAt; }
    public Long getVariantId() { return variantId; }
    public String getVariantCode() { return variantCode; }

    public static class SessionAnswer {
        @SerializedName("question_id")
        private Long questionId;

        @SerializedName("selected_option_id")
        private Long selectedOptionId;

        @SerializedName("is_correct")
        private boolean isCorrect;

        @SerializedName("is_bookmarked")
        private boolean isBookmarked;

        @SerializedName("time_spent_seconds")
        private int timeSpentSeconds;

        public Long getQuestionId() { return questionId; }
        public Long getSelectedOptionId() { return selectedOptionId; }
        public boolean isCorrect() { return isCorrect; }
        public boolean isBookmarked() { return isBookmarked; }
        public int getTimeSpentSeconds() { return timeSpentSeconds; }
    }
}
