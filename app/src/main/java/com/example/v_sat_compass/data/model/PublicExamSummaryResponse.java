package com.example.v_sat_compass.data.model;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;

public class PublicExamSummaryResponse {
    @SerializedName("id")
    private Long id;

    @SerializedName("title")
    private String title;

    @SerializedName("description")
    private String description;

    @SerializedName("examCode")
    private String examCode;

    @SerializedName("subjectId")
    private Long subjectId;

    @SerializedName("questionCount")
    private int questionCount;

    @SerializedName("durationMinutes")
    private int durationMinutes;

    @SerializedName("pricingType")
    private String pricingType;

    @SerializedName("price")
    private BigDecimal price;

    @SerializedName("hasAccess")
    private Boolean hasAccess;

    @SerializedName("examMode")
    private String examMode;

    @SerializedName("difficulty")
    private String difficulty;

    @SerializedName("tags")
    private String tags;

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getExamCode() { return examCode; }
    public Long getSubjectId() { return subjectId; }
    public int getQuestionCount() { return questionCount; }
    public int getDurationMinutes() { return durationMinutes; }
    public String getPricingType() { return pricingType; }
    public Long getPrice() { return price != null ? price.longValue() : null; }
    public Boolean getHasAccess() { return hasAccess; }
    public String getExamMode() { return examMode; }
    public String getDifficulty() { return difficulty; }
    public String getTags() { return tags; }

    public void setId(Long id) { this.id = id; }
    public void setTitle(String title) { this.title = title; }
    public void setDescription(String description) { this.description = description; }
    public void setExamCode(String examCode) { this.examCode = examCode; }
    public void setSubjectId(Long subjectId) { this.subjectId = subjectId; }
    public void setQuestionCount(int questionCount) { this.questionCount = questionCount; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }
    public void setPricingType(String pricingType) { this.pricingType = pricingType; }
    public void setPrice(Long price) { this.price = price != null ? BigDecimal.valueOf(price) : null; }
    public void setHasAccess(Boolean hasAccess) { this.hasAccess = hasAccess; }
    public void setExamMode(String examMode) { this.examMode = examMode; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }
    public void setTags(String tags) { this.tags = tags; }
}
