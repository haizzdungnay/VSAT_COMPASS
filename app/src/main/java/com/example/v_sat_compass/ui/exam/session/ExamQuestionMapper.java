package com.example.v_sat_compass.ui.exam.session;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.session.QuestionOptionContentResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Maps local/offline {@link Question} and backend {@link SessionQuestionContentResponse} payloads
 * into {@link ExamQuestionModel} and provides pure helpers for V-SAT question format metadata.
 */
public final class ExamQuestionMapper {

    public static final String TYPE_TRUE_FALSE = "TRUE_FALSE";
    public static final String TYPE_SINGLE_CHOICE = "SINGLE_CHOICE";
    public static final String TYPE_MATCHING = "MATCHING";
    public static final String TYPE_SHORT_ANSWER = "SHORT_ANSWER";
    public static final String TYPE_FILL_IN_BLANK = "FILL_IN_BLANK";

    private ExamQuestionMapper() {}

    @Nullable
    public static ExamQuestionModel fromQuestion(@Nullable Question question) {
        if (question == null) {
            return null;
        }
        String qType = resolveQuestionType(question.getQuestionType(), question.getQuestionCode());
        List<ExamQuestionModel.OptionItem> optionItems = new ArrayList<>();
        List<Question.Option> rawOptions = question.getOptions();
        if (rawOptions != null) {
            for (int i = 0; i < rawOptions.size(); i++) {
                Question.Option opt = rawOptions.get(i);
                if (opt == null) continue;
                String fallbackLabel = defaultOptionLabel(qType, i);
                String rawLabel = opt.getOptionLabel();
                String label = (rawLabel != null && !rawLabel.trim().isEmpty())
                        ? rawLabel.trim()
                        : fallbackLabel;
                optionItems.add(new ExamQuestionModel.OptionItem(
                        opt.getId(), label, opt.getOptionText(), opt.getImageUrl()));
            }
        }

        List<ExamQuestionModel.MatchingChoiceItem> choices = new ArrayList<>();
        List<Question.MatchingChoice> rawChoices = question.getMatchingChoices();
        if (rawChoices != null) {
            for (Question.MatchingChoice choice : rawChoices) {
                if (choice != null) {
                    choices.add(new ExamQuestionModel.MatchingChoiceItem(
                            choice.getKey(), choice.getText()));
                }
            }
        }

        long id = question.getId() != null ? question.getId() : 0L;
        return new ExamQuestionModel(
                id,
                question.getQuestionCode(),
                qType,
                question.getQuestionText(),
                question.getImageUrl(),
                question.getExplanation(),
                question.getQuestionGroupId(),
                question.getQuestionGroup(),
                optionItems,
                choices
        );
    }

    @Nullable
    public static ExamQuestionModel fromSessionContent(
            @Nullable SessionQuestionContentResponse question
    ) {
        if (question == null) {
            return null;
        }
        String qType = resolveQuestionType(question.getQuestionType(), question.getQuestionCode());
        List<ExamQuestionModel.OptionItem> optionItems = new ArrayList<>();
        List<QuestionOptionContentResponse> rawOptions = question.getOptions();
        if (rawOptions != null) {
            for (int i = 0; i < rawOptions.size(); i++) {
                QuestionOptionContentResponse opt = rawOptions.get(i);
                if (opt == null) continue;
                optionItems.add(new ExamQuestionModel.OptionItem(
                        opt.getId(),
                        defaultOptionLabel(qType, i),
                        opt.getContent(),
                        opt.getImageUrl()));
            }
        }

        List<ExamQuestionModel.MatchingChoiceItem> choices = new ArrayList<>();
        List<SessionQuestionContentResponse.MatchingChoiceDto> rawChoices = question.getMatchingChoices();
        if (rawChoices != null) {
            for (SessionQuestionContentResponse.MatchingChoiceDto choice : rawChoices) {
                if (choice != null) {
                    choices.add(new ExamQuestionModel.MatchingChoiceItem(
                            choice.getKey(), choice.getText()));
                }
            }
        }

        return new ExamQuestionModel(
                question.getId(),
                question.getQuestionCode(),
                qType,
                question.getContent(),
                question.getImageUrl(),
                null,
                question.getQuestionGroupId(),
                question.getQuestionGroup(),
                optionItems,
                choices
        );
    }

    @NonNull
    public static String resolveQuestionType(
            @Nullable String explicitType,
            @Nullable String questionCode
    ) {
        if (explicitType != null && !explicitType.trim().isEmpty()) {
            return explicitType.trim().toUpperCase(Locale.ROOT);
        }
        if (questionCode != null && !questionCode.trim().isEmpty()) {
            String upper = questionCode.toUpperCase(Locale.ROOT);
            if (upper.contains("TF") || upper.contains("TRUE_FALSE")) {
                return TYPE_TRUE_FALSE;
            }
            if (upper.contains("MATCH")) {
                return TYPE_MATCHING;
            }
            if (upper.contains("SA") || upper.contains("SHORT")) {
                return TYPE_SHORT_ANSWER;
            }
        }
        return TYPE_SINGLE_CHOICE;
    }

    public static boolean isShortAnswerType(@Nullable String questionType) {
        return TYPE_SHORT_ANSWER.equalsIgnoreCase(questionType)
                || TYPE_FILL_IN_BLANK.equalsIgnoreCase(questionType);
    }

    @NonNull
    public static String defaultOptionLabel(@Nullable String questionType, int index) {
        if (TYPE_TRUE_FALSE.equalsIgnoreCase(questionType)) {
            return String.valueOf((char) ('a' + index));
        }
        if (TYPE_MATCHING.equalsIgnoreCase(questionType)) {
            return String.valueOf(index + 1);
        }
        return String.valueOf((char) ('A' + index));
    }

    @NonNull
    public static List<String> resolveMatchingChoiceKeys(@Nullable ExamQuestionModel model) {
        return resolveMatchingChoiceKeys(model != null ? model.getMatchingChoices() : null);
    }

    @NonNull
    public static List<String> resolveMatchingChoiceKeys(
            @Nullable List<ExamQuestionModel.MatchingChoiceItem> matchingChoices
    ) {
        List<String> keys = new ArrayList<>();
        if (matchingChoices != null) {
            for (ExamQuestionModel.MatchingChoiceItem choice : matchingChoices) {
                if (choice != null && choice.getKey() != null && !choice.getKey().trim().isEmpty()) {
                    keys.add(choice.getKey().trim());
                }
            }
        }
        if (keys.isEmpty()) {
            return new ArrayList<>(Arrays.asList("A", "B", "C", "D"));
        }
        return keys;
    }

    @NonNull
    public static List<ExamQuestionModel.MatchingChoiceItem> filterDisplayableLegendChoices(
            @Nullable ExamQuestionModel model
    ) {
        return filterDisplayableLegendChoices(model != null ? model.getMatchingChoices() : null);
    }

    @NonNull
    public static List<ExamQuestionModel.MatchingChoiceItem> filterDisplayableLegendChoices(
            @Nullable List<ExamQuestionModel.MatchingChoiceItem> matchingChoices
    ) {
        List<ExamQuestionModel.MatchingChoiceItem> result = new ArrayList<>();
        if (matchingChoices == null) {
            return result;
        }
        for (ExamQuestionModel.MatchingChoiceItem choice : matchingChoices) {
            if (choice == null || choice.getKey() == null || choice.getText() == null) {
                continue;
            }
            String key = choice.getKey().trim();
            String text = choice.getText().trim();
            if (!key.isEmpty() && !text.isEmpty() && !text.equalsIgnoreCase(key)) {
                result.add(new ExamQuestionModel.MatchingChoiceItem(key, text));
            }
        }
        return result;
    }

    @NonNull
    public static List<String> formatMatchingLegendLines(
            @Nullable List<ExamQuestionModel.MatchingChoiceItem> matchingChoices
    ) {
        List<ExamQuestionModel.MatchingChoiceItem> displayable =
                filterDisplayableLegendChoices(matchingChoices);
        List<String> lines = new ArrayList<>(displayable.size());
        for (ExamQuestionModel.MatchingChoiceItem choice : displayable) {
            lines.add(choice.getKey() + ". " + choice.getText());
        }
        return lines;
    }
}
