package com.example.v_sat_compass.ui.exam.session;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java answer-matching and payload-extraction logic for {@link ExamReviewActivity}
 * and {@link ExamReviewOptionRenderer}.
 */
public final class ExamReviewEvaluator {

    private ExamReviewEvaluator() {}

    public static boolean matchesShortAnswer(
            @Nullable String studentInput,
            @Nullable String officialAnswer
    ) {
        if (studentInput == null || officialAnswer == null) {
            return false;
        }
        String normUser = normalizeShortAnswer(studentInput);
        if (normUser.isEmpty()) {
            return false;
        }
        String[] accepted = officialAnswer.split("[|;]");
        for (String candidate : accepted) {
            if (normUser.equals(normalizeShortAnswer(candidate))) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    public static String normalizeShortAnswer(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replace(',', '.').replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static String extractShortAnswer(@Nullable Map<String, Object> payload) {
        if (payload == null) {
            return null;
        }
        Object val = payload.get("value");
        if (val == null) val = payload.get("text");
        if (val == null) val = payload.get("answer");
        if (val == null) {
            return null;
        }
        return String.valueOf(val).trim();
    }

    @Nullable
    public static Boolean extractBooleanChoice(
            @Nullable Map<String, Object> payload,
            @NonNull String keyLower,
            @Nullable String rawLabel
    ) {
        if (payload == null) {
            return null;
        }
        Object raw = payload.get(keyLower);
        if (raw == null && rawLabel != null) {
            raw = payload.get(rawLabel);
        }
        if (raw == null && rawLabel != null) {
            raw = payload.get(rawLabel.toUpperCase(Locale.ROOT));
        }
        if (raw instanceof Boolean) {
            return (Boolean) raw;
        }
        if (raw instanceof String) {
            String s = ((String) raw).trim().toLowerCase(Locale.ROOT);
            if ("true".equals(s) || "1".equals(s) || "đúng".equals(s)) {
                return Boolean.TRUE;
            }
            if ("false".equals(s) || "0".equals(s) || "sai".equals(s)) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    @Nullable
    public static Boolean lookupBoolean(
            @Nullable Map<String, Boolean> map,
            @NonNull String keyLower,
            @Nullable String rawLabel
    ) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        if (map.containsKey(keyLower)) {
            return map.get(keyLower);
        }
        if (rawLabel != null && map.containsKey(rawLabel)) {
            return map.get(rawLabel);
        }
        if (rawLabel != null && map.containsKey(rawLabel.toUpperCase(Locale.ROOT))) {
            return map.get(rawLabel.toUpperCase(Locale.ROOT));
        }
        return null;
    }

    @Nullable
    public static String extractStringChoice(
            @Nullable Map<String, Object> payload,
            @NonNull String itemKey,
            @Nullable String rawLabel
    ) {
        if (payload == null) {
            return null;
        }
        Object raw = payload.get(itemKey);
        if (raw == null && rawLabel != null) {
            raw = payload.get(rawLabel);
        }
        return raw != null ? String.valueOf(raw).trim() : null;
    }

    @Nullable
    public static String lookupString(
            @Nullable Map<String, String> map,
            @NonNull String itemKey,
            @Nullable String rawLabel
    ) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        if (map.containsKey(itemKey)) {
            return map.get(itemKey);
        }
        if (rawLabel != null && map.containsKey(rawLabel)) {
            return map.get(rawLabel);
        }
        return null;
    }

    public static boolean isQuestionAnswered(
            @Nullable String questionType,
            @Nullable Long selectedOptionId,
            @Nullable Map<String, Object> payload,
            @Nullable ExamQuestionModel model
    ) {
        if (ExamQuestionMapper.TYPE_TRUE_FALSE.equalsIgnoreCase(questionType)
                || ExamQuestionMapper.TYPE_MATCHING.equalsIgnoreCase(questionType)) {
            return payload != null && !payload.isEmpty();
        }
        if (ExamQuestionMapper.isShortAnswerType(questionType)) {
            String sa = extractShortAnswer(payload);
            return sa != null && !sa.isEmpty();
        }
        return selectedOptionId != null && model != null && model.hasOptionId(selectedOptionId);
    }

    @NonNull
    public static Set<Long> computeAnsweredQuestionIds(
            @Nullable Map<Long, Long> selectedAnswers,
            @Nullable Map<Long, Map<String, Object>> answerPayloads
    ) {
        Set<Long> set = new HashSet<>();
        if (selectedAnswers != null) {
            for (Map.Entry<Long, Long> entry : selectedAnswers.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    set.add(entry.getKey());
                }
            }
        }
        if (answerPayloads != null) {
            for (Map.Entry<Long, Map<String, Object>> entry : answerPayloads.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty()) {
                    set.add(entry.getKey());
                }
            }
        }
        return set;
    }
}
