package com.example.v_sat_compass.data.model;

import com.google.gson.annotations.SerializedName;

public class AiExplainRequest {
    @SerializedName("questionId")
    private final long questionId;

    @SerializedName("selectedOptionId")
    private final Long selectedOptionId;

    @SerializedName("mode")
    private final String mode;

    @SerializedName("studentAnswerSummary")
    private final String studentAnswerSummary;

    public AiExplainRequest(long questionId, Long selectedOptionId) {
        this(questionId, selectedOptionId, null, null);
    }

    public AiExplainRequest(long questionId, Long selectedOptionId, String mode, String studentAnswerSummary) {
        this.questionId = questionId;
        this.selectedOptionId = selectedOptionId;
        this.mode = mode;
        this.studentAnswerSummary = studentAnswerSummary;
    }

    public long getQuestionId() {
        return questionId;
    }

    public Long getSelectedOptionId() {
        return selectedOptionId;
    }

    public String getMode() {
        return mode;
    }

    public String getStudentAnswerSummary() {
        return studentAnswerSummary;
    }
}
