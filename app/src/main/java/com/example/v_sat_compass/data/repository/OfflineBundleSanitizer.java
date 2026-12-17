package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.model.OfflineExamBundle;
import com.example.v_sat_compass.data.model.Question;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Sanitizes {@link OfflineExamBundle} payloads before persisting to disk (stripping answer keys
 * and explanations without mutating the in-memory bundle) and converts offline bundle items
 * directly into {@link Question} domain models without intermediate JSON round-trips.
 */
public final class OfflineBundleSanitizer {

    private OfflineBundleSanitizer() {}

    public static List<Long> extractQuestionIds(OfflineExamBundle bundle) {
        if (bundle == null || bundle.getQuestions() == null) {
            return Collections.emptyList();
        }
        List<Long> ids = new ArrayList<>(bundle.getQuestions().size());
        for (OfflineExamBundle.QuestionBundleItem question : bundle.getQuestions()) {
            if (question != null && question.getId() != null) {
                ids.add(question.getId());
            }
        }
        return ids;
    }

    public static Question findQuestion(OfflineExamBundle bundle, long questionId) {
        if (bundle == null || bundle.getQuestions() == null) {
            return null;
        }
        for (OfflineExamBundle.QuestionBundleItem question : bundle.getQuestions()) {
            if (question != null && question.getId() != null && question.getId() == questionId) {
                return toQuestion(question);
            }
        }
        return null;
    }

    public static String serializeWithoutAnswerKeys(OfflineExamBundle bundle, Gson gson) {
        JsonElement tree = gson.toJsonTree(bundle);
        if (tree != null && tree.isJsonObject()) {
            JsonObject root = tree.getAsJsonObject();
            JsonElement questionsEl = root.get("questions");
            if (questionsEl != null && questionsEl.isJsonArray()) {
                for (JsonElement qEl : questionsEl.getAsJsonArray()) {
                    if (!qEl.isJsonObject()) {
                        continue;
                    }
                    JsonObject qObj = qEl.getAsJsonObject();
                    qObj.remove("explanation");
                    qObj.remove("explanationHtml");
                    qObj.remove("correctAnswer");
                    qObj.remove("correctOptionIds");
                    JsonElement optsEl = qObj.get("options");
                    if (optsEl != null && optsEl.isJsonArray()) {
                        for (JsonElement oEl : optsEl.getAsJsonArray()) {
                            if (oEl.isJsonObject()) {
                                oEl.getAsJsonObject().remove("isCorrect");
                            }
                        }
                    }
                }
            }
        }
        return gson.toJson(tree);
    }

    public static Question toQuestion(OfflineExamBundle.QuestionBundleItem source) {
        if (source == null) {
            return null;
        }
        Question question = new Question();
        question.setId(source.getId());
        question.setQuestionCode(source.getQuestionCode());
        question.setQuestionText(source.getQuestionText());
        question.setImageUrl(source.getImageUrl());
        question.setQuestionType(source.getQuestionType());
        question.setMaxRawScore(source.getMaxRawScore());
        question.setQuestionGroupId(source.getQuestionGroupId());
        question.setQuestionGroup(source.getQuestionGroup());

        if (source.getMatchingChoices() != null) {
            List<Question.MatchingChoice> choices = new ArrayList<>(source.getMatchingChoices().size());
            for (OfflineExamBundle.MatchingChoiceDto dto : source.getMatchingChoices()) {
                if (dto != null) {
                    choices.add(new Question.MatchingChoice(dto.getKey(), dto.getText()));
                }
            }
            question.setMatchingChoices(choices);
        }

        List<Question.Option> options = new ArrayList<>();
        if (source.getOptions() != null) {
            for (OfflineExamBundle.OptionBundleItem optionItem : source.getOptions()) {
                if (optionItem == null) {
                    continue;
                }
                Question.Option option = new Question.Option();
                option.setId(optionItem.getId());
                option.setOptionLabel(optionItem.getOptionLabel());
                option.setOptionText(optionItem.getOptionText());
                option.setImageUrl(optionItem.getImageUrl());
                option.setDisplayOrder(
                        optionItem.getDisplayOrder() != null ? optionItem.getDisplayOrder() : 0
                );
                options.add(option);
            }
        }
        question.setOptions(options);
        return question;
    }
}
