package com.example.v_sat_compass.data.model;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;

public class PublicExamDetailResponse {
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
}
