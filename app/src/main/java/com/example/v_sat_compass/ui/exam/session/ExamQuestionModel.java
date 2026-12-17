package com.example.v_sat_compass.ui.exam.session;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.util.AudioPlayLimiter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable UI model unifying local/offline {@link com.example.v_sat_compass.data.model.Question}
 * and backend {@link com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse}
 * so session and review screens render all four V-SAT formats through a single code path.
 */
public final class ExamQuestionModel {

    private final long id;
    @Nullable private final String questionCode;
    @NonNull private final String questionType;
    @Nullable private final String content;
    @Nullable private final String imageUrl;
    @Nullable private final String explanation;
    @Nullable private final Long questionGroupId;
    @Nullable private final QuestionGroup questionGroup;
    @NonNull private final List<OptionItem> options;
    @NonNull private final List<MatchingChoiceItem> matchingChoices;

    public ExamQuestionModel(
            long id,
            @Nullable String questionCode,
            @NonNull String questionType,
            @Nullable String content,
            @Nullable String imageUrl,
            @Nullable String explanation,
            @Nullable Long questionGroupId,
            @Nullable QuestionGroup questionGroup,
            @Nullable List<OptionItem> options,
            @Nullable List<MatchingChoiceItem> matchingChoices
    ) {
        this.id = id;
        this.questionCode = questionCode;
        this.questionType = questionType;
        this.content = content;
        this.imageUrl = imageUrl;
        this.explanation = explanation;
        this.questionGroupId = questionGroupId;
        this.questionGroup = questionGroup;
        this.options = options != null
                ? Collections.unmodifiableList(new ArrayList<>(options))
                : Collections.emptyList();
        this.matchingChoices = matchingChoices != null
                ? Collections.unmodifiableList(new ArrayList<>(matchingChoices))
                : Collections.emptyList();
    }

    public long getId() { return id; }
    @Nullable public String getQuestionCode() { return questionCode; }
    @NonNull public String getQuestionType() { return questionType; }
    @Nullable public String getContent() { return content; }
    @Nullable public String getImageUrl() { return imageUrl; }
    @Nullable public String getExplanation() { return explanation; }
    @Nullable public Long getQuestionGroupId() { return questionGroupId; }
    @Nullable public QuestionGroup getQuestionGroup() { return questionGroup; }
    @NonNull public List<OptionItem> getOptions() { return options; }
    @NonNull public List<MatchingChoiceItem> getMatchingChoices() { return matchingChoices; }

    @Nullable
    public String getPassageTitle() {
        return questionGroup != null ? questionGroup.getTitle() : null;
    }

    @Nullable
    public String getPassageText() {
        return questionGroup != null ? questionGroup.getPassageText() : null;
    }

    @Nullable
    public String getPassageImageUrl() {
        return questionGroup != null ? questionGroup.getImageUrl() : null;
    }

    @Nullable
    public String getAudioUrl() {
        return questionGroup != null ? questionGroup.getAudioUrl() : null;
    }

    public boolean isAudioProtected() {
        return questionGroup != null && questionGroup.isAudioProtected();
    }

    public int getAudioMaxPlays() {
        if (questionGroup == null || questionGroup.getMaxPlays() == null) {
            return AudioPlayLimiter.DEFAULT_MAX_PLAYS;
        }
        return questionGroup.getMaxPlays();
    }

    @Nullable
    public Long getEffectiveGroupId() {
        if (questionGroup != null && questionGroup.getId() != null) {
            return questionGroup.getId();
        }
        return questionGroupId;
    }

    public boolean hasOptionId(@Nullable Long optionId) {
        if (optionId == null) {
            return false;
        }
        for (OptionItem option : options) {
            if (optionId.equals(option.getId())) {
                return true;
            }
        }
        return false;
    }

    public static final class OptionItem {
        @Nullable private final Long id;
        @NonNull private final String label;
        @Nullable private final String text;
        @Nullable private final String imageUrl;

        public OptionItem(
                @Nullable Long id,
                @NonNull String label,
                @Nullable String text,
                @Nullable String imageUrl
        ) {
            this.id = id;
            this.label = label;
            this.text = text;
            this.imageUrl = imageUrl;
        }

        @Nullable public Long getId() { return id; }
        @NonNull public String getLabel() { return label; }
        @Nullable public String getText() { return text; }
        @Nullable public String getImageUrl() { return imageUrl; }
    }

    public static final class MatchingChoiceItem {
        @Nullable private final String key;
        @Nullable private final String text;

        public MatchingChoiceItem(@Nullable String key, @Nullable String text) {
            this.key = key;
            this.text = text;
        }

        @Nullable public String getKey() { return key; }
        @Nullable public String getText() { return text; }
    }
}
