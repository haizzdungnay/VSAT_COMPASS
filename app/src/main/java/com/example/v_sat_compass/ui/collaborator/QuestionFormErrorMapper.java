package com.example.v_sat_compass.ui.collaborator;

import android.content.Context;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.validation.QuestionFormValidator;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Map;

/**
 * Maps {@link QuestionFormValidator.ValidationResult} error codes to localized string resource IDs
 * and applies/clears them across question form {@link TextInputLayout} fields.
 */
public final class QuestionFormErrorMapper {

    public static final class FieldLayouts {
        public final TextInputLayout layoutSubject;
        public final TextInputLayout layoutTopic;
        public final TextInputLayout layoutDifficulty;
        public final TextInputLayout layoutQuestionType;
        public final TextInputLayout layoutQuestionText;
        public final TextInputLayout layoutExplanation;
        public final TextInputLayout layoutSource;
        public final TextInputLayout layoutTags;
        public final TextInputLayout layoutImageUrl;

        public FieldLayouts(
                TextInputLayout layoutSubject,
                TextInputLayout layoutTopic,
                TextInputLayout layoutDifficulty,
                TextInputLayout layoutQuestionType,
                TextInputLayout layoutQuestionText,
                TextInputLayout layoutExplanation,
                TextInputLayout layoutSource,
                TextInputLayout layoutTags,
                TextInputLayout layoutImageUrl
        ) {
            this.layoutSubject = layoutSubject;
            this.layoutTopic = layoutTopic;
            this.layoutDifficulty = layoutDifficulty;
            this.layoutQuestionType = layoutQuestionType;
            this.layoutQuestionText = layoutQuestionText;
            this.layoutExplanation = layoutExplanation;
            this.layoutSource = layoutSource;
            this.layoutTags = layoutTags;
            this.layoutImageUrl = layoutImageUrl;
        }
    }

    private QuestionFormErrorMapper() {}

    @StringRes
    public static int resolveRequired(@Nullable String error, @StringRes int requiredRes) {
        return QuestionFormValidator.ERROR_REQUIRED.equals(error) ? requiredRes : 0;
    }

    @StringRes
    public static int resolveQuestionTextError(@Nullable String error) {
        if (QuestionFormValidator.ERROR_REQUIRED.equals(error)) {
            return R.string.ccq_validation_question_text_required;
        }
        if (QuestionFormValidator.ERROR_TOO_LONG.equals(error)) {
            return R.string.ccq_validation_question_text_too_long;
        }
        return 0;
    }

    @StringRes
    public static int resolveOptionTextError(@Nullable String error) {
        if (QuestionFormValidator.ERROR_REQUIRED.equals(error)) {
            return R.string.ccq_validation_option_text_required;
        }
        if (QuestionFormValidator.ERROR_TOO_LONG.equals(error)) {
            return R.string.ccq_validation_option_text_too_long;
        }
        return 0;
    }

    @StringRes
    public static int resolveTooLongError(@Nullable String error, @StringRes int fallbackRes) {
        return QuestionFormValidator.ERROR_TOO_LONG.equals(error) ? fallbackRes : 0;
    }

    @StringRes
    public static int resolveOptionsError(@Nullable String error, @StringRes int fallbackRes) {
        if (QuestionFormValidator.ERROR_OPTIONS_MIN.equals(error)) {
            return R.string.ccq_validation_options_min;
        }
        if (QuestionFormValidator.ERROR_OPTIONS_MAX.equals(error)) {
            return R.string.ccq_validation_options_max;
        }
        return fallbackRes;
    }

    @StringRes
    public static int resolveFormError(@Nullable String error, @StringRes int fallbackRes) {
        if (QuestionFormValidator.ERROR_SINGLE_CHOICE_CORRECT.equals(error)) {
            return R.string.ccq_validation_single_choice_correct;
        }
        if (QuestionFormValidator.ERROR_MULTI_CHOICE_CORRECT.equals(error)) {
            return R.string.ccq_validation_multi_choice_correct;
        }
        if (QuestionFormValidator.ERROR_TRUE_FALSE_SIZE.equals(error)
                || QuestionFormValidator.ERROR_TRUE_FALSE_CORRECT.equals(error)) {
            return R.string.ccq_validation_true_false_correct;
        }
        return fallbackRes;
    }

    @StringRes
    public static int resolveToastError(
            @Nullable QuestionFormValidator.ValidationResult result,
            @StringRes int fallbackRes
    ) {
        if (result == null) {
            return 0;
        }
        if (result.getFormError() != null) {
            return resolveFormError(result.getFormError(), fallbackRes);
        }
        Map<String, String> errors = result.getFieldErrors();
        if (errors != null && errors.containsKey(QuestionFormValidator.FIELD_OPTIONS)) {
            return resolveOptionsError(errors.get(QuestionFormValidator.FIELD_OPTIONS), fallbackRes);
        }
        return 0;
    }

    public static void applyErrors(
            @NonNull Context context,
            @NonNull FieldLayouts layouts,
            @NonNull QuestionOptionEditorController optionController,
            @NonNull QuestionFormValidator.ValidationResult result,
            @StringRes int fallbackRes,
            boolean includeTaxonomyRequired
    ) {
        Map<String, String> errors = result.getFieldErrors();
        if (includeTaxonomyRequired) {
            setErrorRes(context, layouts.layoutSubject, resolveRequired(
                    errors.get(QuestionFormValidator.FIELD_SUBJECT_ID),
                    R.string.ccq_validation_subject_required));
            setErrorRes(context, layouts.layoutTopic, resolveRequired(
                    errors.get(QuestionFormValidator.FIELD_TOPIC_ID),
                    R.string.ccq_validation_topic_required));
            setErrorRes(context, layouts.layoutDifficulty, resolveRequired(
                    errors.get(QuestionFormValidator.FIELD_DIFFICULTY),
                    R.string.ccq_validation_difficulty_required));
            setErrorRes(context, layouts.layoutQuestionType, resolveRequired(
                    errors.get(QuestionFormValidator.FIELD_QUESTION_TYPE),
                    R.string.ccq_validation_type_required));
        }
        setErrorRes(context, layouts.layoutQuestionText, resolveQuestionTextError(
                errors.get(QuestionFormValidator.FIELD_QUESTION_TEXT)));
        setErrorRes(context, layouts.layoutExplanation, resolveTooLongError(
                errors.get(QuestionFormValidator.FIELD_EXPLANATION), fallbackRes));
        setErrorRes(context, layouts.layoutSource, resolveTooLongError(
                errors.get(QuestionFormValidator.FIELD_SOURCE), fallbackRes));
        setErrorRes(context, layouts.layoutTags, resolveTooLongError(
                errors.get(QuestionFormValidator.FIELD_TAGS), fallbackRes));
        setErrorRes(context, layouts.layoutImageUrl, resolveTooLongError(
                errors.get(QuestionFormValidator.FIELD_IMAGE_URL), fallbackRes));

        optionController.applyOptionErrors(context, errors);

        int toastRes = resolveToastError(result, fallbackRes);
        if (toastRes != 0) {
            Toast.makeText(context, toastRes, Toast.LENGTH_SHORT).show();
        }
    }

    public static void clearErrors(
            @NonNull FieldLayouts layouts,
            @NonNull QuestionOptionEditorController optionController
    ) {
        layouts.layoutSubject.setError(null);
        layouts.layoutTopic.setError(null);
        layouts.layoutDifficulty.setError(null);
        layouts.layoutQuestionType.setError(null);
        layouts.layoutQuestionText.setError(null);
        layouts.layoutExplanation.setError(null);
        layouts.layoutSource.setError(null);
        layouts.layoutTags.setError(null);
        layouts.layoutImageUrl.setError(null);
        optionController.clearErrors();
    }

    private static void setErrorRes(
            @NonNull Context context,
            @Nullable TextInputLayout layout,
            @StringRes int errorRes
    ) {
        if (layout != null) {
            layout.setError(errorRes != 0 ? context.getString(errorRes) : null);
        }
    }
}
