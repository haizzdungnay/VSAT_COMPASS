package com.example.v_sat_compass.data.model.admission;

import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.List;

public class AdmissionPredictionResponse {
    @SerializedName("totalScore")
    private Double totalScore;

    @SerializedName("subjectCombo")
    private String subjectCombo;

    @SerializedName("year")
    private Integer year;

    @SerializedName("region")
    private String region;

    @SerializedName("safeCount")
    private int safeCount;

    @SerializedName("fitCount")
    private int fitCount;

    @SerializedName("riskCount")
    private int riskCount;

    @SerializedName("totalEvaluated")
    private int totalEvaluated;

    @SerializedName("predictions")
    private List<PredictionItem> predictions;

    public Double getTotalScore() { return totalScore; }
    public String getSubjectCombo() { return subjectCombo; }
    public Integer getYear() { return year; }
    public String getRegion() { return region; }
    public int getSafeCount() { return safeCount; }
    public int getFitCount() { return fitCount; }
    public int getRiskCount() { return riskCount; }
    public int getTotalEvaluated() { return totalEvaluated; }
    public List<PredictionItem> getPredictions() {
        return predictions != null ? predictions : Collections.emptyList();
    }

    public static class PredictionItem {
        @SerializedName("benchmarkId")
        private Long benchmarkId;

        @SerializedName("universityId")
        private Long universityId;

        @SerializedName("universityCode")
        private String universityCode;

        @SerializedName("universityName")
        private String universityName;

        @SerializedName("region")
        private String region;

        @SerializedName("majorCode")
        private String majorCode;

        @SerializedName("majorName")
        private String majorName;

        @SerializedName("subjectCombo")
        private String subjectCombo;

        @SerializedName("year")
        private Integer year;

        @SerializedName("cutoffScore")
        private Double cutoffScore;

        @SerializedName("delta")
        private Double delta;

        @SerializedName("classification")
        private String classification;

        @SerializedName("notes")
        private String notes;

        public Long getBenchmarkId() { return benchmarkId; }
        public Long getUniversityId() { return universityId; }
        public String getUniversityCode() { return universityCode; }
        public String getUniversityName() { return universityName; }
        public String getRegion() { return region; }
        public String getMajorCode() { return majorCode; }
        public String getMajorName() { return majorName; }
        public String getSubjectCombo() { return subjectCombo; }
        public Integer getYear() { return year; }
        public Double getCutoffScore() { return cutoffScore; }
        public Double getDelta() { return delta; }
        public String getClassification() { return classification; }
        public String getNotes() { return notes; }
    }
}
