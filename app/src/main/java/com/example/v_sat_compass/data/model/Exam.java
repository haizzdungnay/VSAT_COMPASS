package com.example.v_sat_compass.data.model;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

public class Exam {
    @SerializedName("id")
    private Long id;

    @SerializedName("title")
    private String title;

    @SerializedName("description")
    private String description;

    @SerializedName("exam_code")
    private String examCode;

    @SerializedName("subject_name")
    private String subjectName;

    @SerializedName("total_questions")
    private int totalQuestions;

    @SerializedName("duration_minutes")
    private int durationMinutes;

    @SerializedName("passing_score")
    private double passingScore;

    @SerializedName("pricing_type")
    private String pricingType;

    @SerializedName(value = "price", alternate = {"exam_price"})
    private BigDecimal price;

    @SerializedName(value = "has_access", alternate = {"hasAccess"})
    private Boolean hasAccess;

    @SerializedName(value = "exam_mode", alternate = {"examMode"})
    private String examMode;

    @SerializedName("subject_id")
    private Long subjectId;

    @SerializedName("status")
    private String status;

    @SerializedName("difficulty")
    private String difficulty;

    @SerializedName("questions")
    private List<ExamQuestion> questions;

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getExamCode() { return examCode; }
    public String getSubjectName() { return subjectName; }
    public int getTotalQuestions() { return totalQuestions; }
    public int getDurationMinutes() { return durationMinutes; }
    public double getPassingScore() { return passingScore; }
    public String getPricingType() { return pricingType; }
    public Long getPrice() { return price != null ? price.longValue() : null; }
    public Boolean getHasAccess() { return hasAccess; }
    public String getExamMode() { return examMode; }
    public Long getSubjectId() { return subjectId; }
    public String getStatus() { return status; }
    public String getDifficulty() { return difficulty; }

    public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
    public void setPricingType(String pricingType) { this.pricingType = pricingType; }
    public void setPrice(Long price) { this.price = price != null ? BigDecimal.valueOf(price) : null; }
    public void setHasAccess(Boolean hasAccess) { this.hasAccess = hasAccess; }
    public void setExamMode(String examMode) { this.examMode = examMode; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }
    public List<ExamQuestion> getQuestions() { return questions; }

    public boolean isFree() {
        return pricingType == null || "FREE".equalsIgnoreCase(pricingType.trim());
    }

    public boolean isAccessible() {
        return isFree() || Boolean.TRUE.equals(hasAccess);
    }

    public static String formatVnd(Long amount) {
        if (amount == null || amount <= 0L) {
            return "Miễn phí";
        }
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator('.');
        DecimalFormat df = new DecimalFormat("#,###", symbols);
        return df.format(amount) + "đ";
    }

    public static class ExamQuestion {
        @SerializedName("question_id")
        private Long questionId;

        @SerializedName("question_code")
        private String questionCode;

        @SerializedName("question_order")
        private int questionOrder;

        public Long getQuestionId() { return questionId; }
        public String getQuestionCode() { return questionCode; }
        public int getQuestionOrder() { return questionOrder; }
    }
}
