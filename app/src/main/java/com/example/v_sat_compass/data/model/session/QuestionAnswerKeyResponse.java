package com.example.v_sat_compass.data.model.session;

import com.example.v_sat_compass.data.model.Question;
import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class QuestionAnswerKeyResponse {
    @SerializedName("questionId")
    private long questionId;

    @SerializedName("correctOptionIds")
    private List<Long> correctOptionIds;

    @SerializedName("explanation")
    private String explanation;

    @SerializedName("correctTrueFalse")
    private Map<String, Boolean> correctTrueFalse;

    @SerializedName("correctShortAnswer")
    private String correctShortAnswer;

    @SerializedName("correctMatching")
    private Map<String, String> correctMatching;

    public QuestionAnswerKeyResponse() {}

    /**
     * Builds an answer key from a local/sample {@link Question} when reviewing offline or sample exams.
     * Returns {@code null} if the local question carries no answer key metadata (e.g., encrypted offline
     * bundles where keys are intentionally stripped).
     */
    public static QuestionAnswerKeyResponse fromLocalQuestion(Question question) {
        if (question == null) return null;
        List<Long> optionIds = new ArrayList<>();
        if (question.getCorrectOptionIds() != null && !question.getCorrectOptionIds().isEmpty()) {
            optionIds.addAll(question.getCorrectOptionIds());
        } else if (question.getOptions() != null) {
            for (Question.Option opt : question.getOptions()) {
                if (opt != null && opt.getId() != null && opt.isCorrect()) {
                    optionIds.add(opt.getId());
                }
            }
        }
        boolean hasTf = question.getCorrectTrueFalse() != null && !question.getCorrectTrueFalse().isEmpty();
        boolean hasMatch = question.getCorrectMatching() != null && !question.getCorrectMatching().isEmpty();
        boolean hasShort = question.getCorrectShortAnswer() != null && !question.getCorrectShortAnswer().trim().isEmpty();
        if (optionIds.isEmpty() && !hasTf && !hasMatch && !hasShort) {
            return null;
        }
        QuestionAnswerKeyResponse key = new QuestionAnswerKeyResponse();
        key.questionId = question.getId() != null ? question.getId() : 0L;
        key.correctOptionIds = optionIds;
        key.explanation = question.getExplanation();
        key.correctTrueFalse = question.getCorrectTrueFalse();
        key.correctShortAnswer = question.getCorrectShortAnswer();
        key.correctMatching = question.getCorrectMatching();
        return key;
    }

    public long getQuestionId() { return questionId; }

    public List<Long> getCorrectOptionIds() {
        return correctOptionIds != null ? correctOptionIds : Collections.emptyList();
    }

    public String getExplanation() { return explanation; }

    public Map<String, Boolean> getCorrectTrueFalse() {
        return correctTrueFalse != null ? correctTrueFalse : Collections.emptyMap();
    }

    public String getCorrectShortAnswer() { return correctShortAnswer; }

    public Map<String, String> getCorrectMatching() {
        return correctMatching != null ? correctMatching : Collections.emptyMap();
    }
}
