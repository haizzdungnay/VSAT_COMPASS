package com.example.v_sat_compass.ui.common;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.question.QuestionOptionResponse;
import com.example.v_sat_compass.data.model.question.QuestionResponse;
import com.example.v_sat_compass.databinding.ItemQuestionOptionViewBinding;
import com.example.v_sat_compass.util.IsoDateFormatter;
import com.example.v_sat_compass.util.QuestionEnumFormatter;
import com.example.v_sat_compass.util.UiUtils;

import java.util.List;

/**
 * Shared read-only question detail binder used by collaborator detail and admin review screens.
 */
public final class QuestionDetailReadOnlyBinder {

    public static final class Views {
        public final TextView textQuestionCode;
        public final TextView badgeStatus;
        public final TextView badgeDifficulty;
        public final TextView badgeQuestionType;
        public final TextView textSubject;
        public final TextView textTopic;
        public final TextView textSubtopic;
        public final TextView textQuestionText;
        public final ViewGroup containerOptionViews;
        public final View sectionExplanation;
        public final TextView textExplanation;
        public final TextView textSource;
        public final TextView textTags;
        public final TextView textImageUrl;
        @Nullable
        public final TextView textCreatedBy;
        @Nullable
        public final TextView textReviewedBy;
        public final TextView textCreatedAt;
        public final TextView textUpdatedAt;
        public final TextView textVersion;

        public Views(
                TextView textQuestionCode,
                TextView badgeStatus,
                TextView badgeDifficulty,
                TextView badgeQuestionType,
                TextView textSubject,
                TextView textTopic,
                TextView textSubtopic,
                TextView textQuestionText,
                ViewGroup containerOptionViews,
                View sectionExplanation,
                TextView textExplanation,
                TextView textSource,
                TextView textTags,
                TextView textImageUrl,
                @Nullable TextView textCreatedBy,
                @Nullable TextView textReviewedBy,
                TextView textCreatedAt,
                TextView textUpdatedAt,
                TextView textVersion
        ) {
            this.textQuestionCode = textQuestionCode;
            this.badgeStatus = badgeStatus;
            this.badgeDifficulty = badgeDifficulty;
            this.badgeQuestionType = badgeQuestionType;
            this.textSubject = textSubject;
            this.textTopic = textTopic;
            this.textSubtopic = textSubtopic;
            this.textQuestionText = textQuestionText;
            this.containerOptionViews = containerOptionViews;
            this.sectionExplanation = sectionExplanation;
            this.textExplanation = textExplanation;
            this.textSource = textSource;
            this.textTags = textTags;
            this.textImageUrl = textImageUrl;
            this.textCreatedBy = textCreatedBy;
            this.textReviewedBy = textReviewedBy;
            this.textCreatedAt = textCreatedAt;
            this.textUpdatedAt = textUpdatedAt;
            this.textVersion = textVersion;
        }
    }

    private QuestionDetailReadOnlyBinder() {}

    public static void bind(
            @NonNull Context context,
            @NonNull Views views,
            @NonNull QuestionResponse question,
            @Nullable String emptyOptionsPlaceholder
    ) {
        views.textQuestionCode.setText(UiUtils.nonEmpty(question.getQuestionCode()));
        bindEnumBadge(
                context,
                views.badgeStatus,
                QuestionEnumFormatter.statusLabelRes(question.getStatus()),
                question.getStatus(),
                QuestionEnumFormatter.statusColorRes(question.getStatus())
        );
        bindEnumBadge(
                context,
                views.badgeDifficulty,
                QuestionEnumFormatter.difficultyLabelRes(question.getDifficulty()),
                question.getDifficulty(),
                QuestionEnumFormatter.difficultyColorRes(question.getDifficulty())
        );
        QuestionEnumFormatter.bindEnumLabel(
                views.badgeQuestionType,
                QuestionEnumFormatter.questionTypeLabelRes(question.getQuestionType()),
                question.getQuestionType()
        );

        bindIdText(context, views.textSubject, question.getSubjectId(), R.string.cqd_label_subject_id);
        bindIdText(context, views.textTopic, question.getTopicId(), R.string.cqd_label_topic_id);
        bindIdText(context, views.textSubtopic, question.getSubtopicId(), R.string.cqd_label_subtopic_id);
        views.textQuestionText.setText(UiUtils.nonEmpty(question.getQuestionText()));

        renderOptionViews(context, views.containerOptionViews, question.getOptions(), emptyOptionsPlaceholder);
        bindOptionalSection(views.sectionExplanation, views.textExplanation, question.getExplanation());
        bindOptionalFormattedText(context, views.textSource, question.getSource(), R.string.cqd_label_source);
        bindOptionalFormattedText(context, views.textTags, question.getTags(), R.string.cqd_label_tags);
        bindOptionalFormattedText(context, views.textImageUrl, question.getImageUrl(),
                R.string.cqd_label_image_url);

        if (views.textCreatedBy != null) {
            bindActorText(views.textCreatedBy, "Người tạo", question.getCreatedBy());
        }
        if (views.textReviewedBy != null) {
            bindActorText(views.textReviewedBy, "Người duyệt", question.getReviewedBy());
        }

        views.textCreatedAt.setText(context.getString(
                R.string.cqd_label_created_at,
                IsoDateFormatter.formatDateTimeMinute(question.getCreatedAt())
        ));
        views.textUpdatedAt.setText(context.getString(
                R.string.cqd_label_updated_at,
                IsoDateFormatter.formatDateTimeMinute(question.getUpdatedAt())
        ));
        views.textVersion.setText(context.getString(
                R.string.cqd_label_version,
                question.getVersion() != null ? question.getVersion() : 0
        ));
    }

    private static void renderOptionViews(
            @NonNull Context context,
            @NonNull ViewGroup container,
            @Nullable List<QuestionOptionResponse> options,
            @Nullable String emptyPlaceholder
    ) {
        container.removeAllViews();
        if (options == null || options.isEmpty()) {
            if (!UiUtils.isBlank(emptyPlaceholder)) {
                TextView empty = new TextView(context);
                empty.setText(emptyPlaceholder);
                empty.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
                empty.setTextSize(13);
                container.addView(empty);
            }
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(context);
        for (int i = 0; i < options.size(); i++) {
            QuestionOptionResponse option = options.get(i);
            ItemQuestionOptionViewBinding rowBinding = ItemQuestionOptionViewBinding.inflate(
                    inflater,
                    container,
                    false
            );
            String fallbackLabel = emptyPlaceholder != null ? String.valueOf((char) ('A' + i)) : "";
            rowBinding.textOptionLabel.setText(UiUtils.nonEmpty(option.getOptionLabel(), fallbackLabel));
            rowBinding.textOptionText.setText(UiUtils.nonEmpty(option.getOptionText()));
            rowBinding.badgeCorrect.setVisibility(Boolean.TRUE.equals(option.getIsCorrect())
                    ? View.VISIBLE
                    : View.GONE);
            container.addView(rowBinding.getRoot());
        }
    }

    private static void bindEnumBadge(
            @NonNull Context context,
            @NonNull TextView view,
            @StringRes int labelRes,
            @Nullable Enum<?> fallback,
            @ColorRes int colorRes
    ) {
        QuestionEnumFormatter.bindEnumLabel(view, labelRes, fallback);
        view.setBackgroundColor(ContextCompat.getColor(context, colorRes));
    }

    private static void bindIdText(
            @NonNull Context context,
            @NonNull TextView view,
            @Nullable Long id,
            @StringRes int labelRes
    ) {
        view.setVisibility(id != null ? View.VISIBLE : View.GONE);
        if (id != null) {
            view.setText(context.getString(labelRes, id));
        }
    }

    private static void bindActorText(
            @NonNull TextView view,
            @NonNull String label,
            @Nullable Long id
    ) {
        view.setVisibility(id != null ? View.VISIBLE : View.GONE);
        if (id != null) {
            view.setText(label + " #" + id);
        }
    }

    private static void bindOptionalSection(
            @NonNull View section,
            @NonNull TextView valueView,
            @Nullable String value
    ) {
        boolean visible = !UiUtils.isBlank(value);
        section.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            valueView.setText(value);
        }
    }

    private static void bindOptionalFormattedText(
            @NonNull Context context,
            @NonNull TextView view,
            @Nullable String value,
            @StringRes int labelRes
    ) {
        boolean visible = !UiUtils.isBlank(value);
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            view.setText(context.getString(labelRes, value));
        }
    }
}
