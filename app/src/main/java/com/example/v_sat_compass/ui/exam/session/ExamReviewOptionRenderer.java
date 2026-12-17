package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.session.QuestionAnswerKeyResponse;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.card.MaterialCardView;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Renders post-exam review cards across all four V-SAT formats ({@code TRUE_FALSE},
 * {@code SINGLE_CHOICE}, {@code MATCHING}, {@code SHORT_ANSWER}) from {@link ExamQuestionModel}
 * and {@link QuestionAnswerKeyResponse}.
 */
public class ExamReviewOptionRenderer {

    private final Context context;

    public ExamReviewOptionRenderer(@NonNull Context context) {
        this.context = context;
    }

    public void render(
            @NonNull LinearLayout container,
            @Nullable ExamQuestionModel model,
            @Nullable Long selectedOptionId,
            @Nullable Map<String, Object> userPayload,
            @Nullable QuestionAnswerKeyResponse answerKey
    ) {
        ExamFormatUiHelper.clearOptionContainer(container);
        if (model == null) return;

        String qType = model.getQuestionType();
        container.addView(ExamFormatUiHelper.createFormatBadge(context, qType));

        if (ExamQuestionMapper.TYPE_TRUE_FALSE.equalsIgnoreCase(qType)) {
            renderTrueFalseReview(container, model.getOptions(), userPayload, answerKey);
        } else if (ExamQuestionMapper.TYPE_MATCHING.equalsIgnoreCase(qType)) {
            renderMatchingReview(container, model, userPayload, answerKey);
        } else if (ExamQuestionMapper.isShortAnswerType(qType)) {
            renderShortAnswerReview(container, userPayload, answerKey);
        } else {
            renderSingleChoiceReview(container, model.getOptions(), selectedOptionId, answerKey);
        }
    }

    private void renderTrueFalseReview(
            LinearLayout container,
            List<ExamQuestionModel.OptionItem> rows,
            @Nullable Map<String, Object> userPayload,
            @Nullable QuestionAnswerKeyResponse answerKey
    ) {
        Map<String, Boolean> correctMap = answerKey != null
                ? answerKey.getCorrectTrueFalse()
                : Collections.emptyMap();

        for (ExamQuestionModel.OptionItem row : rows) {
            String propKey = row.getLabel().toLowerCase(Locale.ROOT);
            Boolean userChoice = ExamReviewEvaluator.extractBooleanChoice(userPayload, propKey, row.getLabel());
            Boolean correctChoice = ExamReviewEvaluator.lookupBoolean(correctMap, propKey, row.getLabel());

            boolean hasKey = correctChoice != null;
            boolean hasUser = userChoice != null;
            boolean matched = hasKey && hasUser && correctChoice.equals(userChoice);
            boolean wrong = hasKey && hasUser && !correctChoice.equals(userChoice);

            MaterialCardView card = buildReviewCard(matched, wrong, hasKey && !hasUser, !hasKey && hasUser);
            LinearLayout body = buildVerticalCardBody(14, 12);

            body.addView(buildLabeledStatementRow(row.getLabel() + ")", row.getText(), matched, wrong));
            ExamFormatUiHelper.addOptionImageIfPresent(context, body, row.getImageUrl(), 8);

            String userText = hasUser
                    ? (userChoice ? "Bạn chọn: Đúng" : "Bạn chọn: Sai")
                    : "Bạn chọn: Chưa chọn";
            String keyText = hasKey
                    ? (correctChoice ? "Đáp án đúng: Đúng" : "Đáp án đúng: Sai")
                    : null;
            body.addView(buildComparisonStatusRow(userText, keyText, matched, wrong));

            card.addView(body);
            container.addView(card);
        }
    }

    private void renderMatchingReview(
            LinearLayout container,
            ExamQuestionModel model,
            @Nullable Map<String, Object> userPayload,
            @Nullable QuestionAnswerKeyResponse answerKey
    ) {
        MaterialCardView legendCard = ExamFormatUiHelper.createMatchingLegendCard(
                context, model.getMatchingChoices());
        if (legendCard != null) container.addView(legendCard);

        Map<String, String> correctMap = answerKey != null
                ? answerKey.getCorrectMatching()
                : Collections.emptyMap();
        List<ExamQuestionModel.OptionItem> rows = model.getOptions();

        for (int i = 0; i < rows.size(); i++) {
            ExamQuestionModel.OptionItem row = rows.get(i);
            String itemKey = String.valueOf(i + 1);
            String userVal = ExamReviewEvaluator.extractStringChoice(userPayload, itemKey, row.getLabel());
            String correctVal = ExamReviewEvaluator.lookupString(correctMap, itemKey, row.getLabel());

            boolean hasKey = !UiUtils.isBlank(correctVal);
            boolean hasUser = !UiUtils.isBlank(userVal);
            boolean matched = hasKey && hasUser && correctVal.equalsIgnoreCase(userVal);
            boolean wrong = hasKey && hasUser && !correctVal.equalsIgnoreCase(userVal);

            MaterialCardView card = buildReviewCard(matched, wrong, hasKey && !hasUser, !hasKey && hasUser);
            LinearLayout body = buildVerticalCardBody(14, 12);

            body.addView(buildLabeledStatementRow(itemKey + ".", row.getText(), matched, wrong));
            ExamFormatUiHelper.addOptionImageIfPresent(context, body, row.getImageUrl(), 8);

            String userText = hasUser ? "Bạn ghép: " + userVal : "Bạn ghép: Chưa ghép";
            String keyText = hasKey ? "Đáp án đúng: " + correctVal : null;
            body.addView(buildComparisonStatusRow(userText, keyText, matched, wrong));

            card.addView(body);
            container.addView(card);
        }
    }

    private void renderShortAnswerReview(
            LinearLayout container,
            @Nullable Map<String, Object> userPayload,
            @Nullable QuestionAnswerKeyResponse answerKey
    ) {
        String userAnswer = ExamReviewEvaluator.extractShortAnswer(userPayload);
        String correctAnswer = answerKey != null ? answerKey.getCorrectShortAnswer() : null;

        boolean hasUser = !UiUtils.isBlank(userAnswer);
        boolean hasKey = !UiUtils.isBlank(correctAnswer);
        boolean matched = hasUser && hasKey
                && ExamReviewEvaluator.matchesShortAnswer(userAnswer, correctAnswer);
        boolean wrong = hasUser && hasKey && !matched;

        MaterialCardView card = buildReviewCard(matched, wrong, hasKey && !hasUser, !hasKey && hasUser);
        LinearLayout body = buildVerticalCardBody(16, 14);

        body.addView(buildCaption("Đáp án của bạn:"));
        body.addView(buildValueText(
                hasUser ? userAnswer : "Chưa trả lời",
                matched ? R.color.success : (wrong ? R.color.error : R.color.text_primary)));

        if (hasKey) {
            View divider = new View(context);
            divider.setBackgroundColor(ContextCompat.getColor(context, R.color.divider));
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, UiUtils.dpToPx(context, 1));
            int margin = UiUtils.dpToPx(context, 10);
            divLp.topMargin = margin;
            divLp.bottomMargin = margin;
            divider.setLayoutParams(divLp);
            body.addView(divider);

            body.addView(buildCaption("Đáp án đúng:"));
            body.addView(buildValueText(correctAnswer.trim(), R.color.success));
        }

        card.addView(body);
        container.addView(card);
    }

    private void renderSingleChoiceReview(
            LinearLayout container,
            List<ExamQuestionModel.OptionItem> rows,
            @Nullable Long selectedOptionId,
            @Nullable QuestionAnswerKeyResponse answerKey
    ) {
        List<Long> correctOptionIds = answerKey != null
                ? answerKey.getCorrectOptionIds()
                : Collections.emptyList();
        boolean hasKey = !correctOptionIds.isEmpty();
        int padH = UiUtils.dpToPx(context, 14);
        int padV = UiUtils.dpToPx(context, 12);

        for (ExamQuestionModel.OptionItem row : rows) {
            boolean isThis = row.getId() != null && row.getId().equals(selectedOptionId);
            boolean isCorrect = row.getId() != null && correctOptionIds.contains(row.getId());

            MaterialCardView card = buildReviewCard(
                    isCorrect && isThis,
                    hasKey && isThis && !isCorrect,
                    isCorrect && !isThis,
                    !hasKey && isThis);

            LinearLayout inner = new LinearLayout(context);
            inner.setOrientation(LinearLayout.HORIZONTAL);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.setPadding(padH, padV, padH, padV);

            TextView tvLabel = new TextView(context);
            tvLabel.setText(row.getLabel() + ".");
            tvLabel.setTextSize(14);
            tvLabel.setTypeface(null, Typeface.BOLD);
            int labelColorRes = isCorrect
                    ? R.color.success
                    : (isThis ? (hasKey ? R.color.error : R.color.primary) : R.color.text_secondary);
            tvLabel.setTextColor(ContextCompat.getColor(context, labelColorRes));
            LinearLayout.LayoutParams labelLp = wrapParams();
            labelLp.rightMargin = UiUtils.dpToPx(context, 8);
            tvLabel.setLayoutParams(labelLp);

            View contentView = KaTeXHelper.createOptionContentView(
                    context, row.getText(), 14, ContextCompat.getColor(context, R.color.text_primary), null);

            inner.addView(tvLabel);
            inner.addView(ExamFormatUiHelper.wrapOptionContentWithImage(
                    context, contentView, row.getImageUrl()));

            if (isCorrect && isThis) {
                inner.addView(buildStatusIcon("✓", R.color.success));
            } else if (isCorrect) {
                inner.addView(buildStatusLabel(
                        context.getString(R.string.review_option_correct_label), R.color.success));
            } else if (isThis && hasKey) {
                LinearLayout statusCol = new LinearLayout(context);
                statusCol.setOrientation(LinearLayout.VERTICAL);
                statusCol.setGravity(Gravity.CENTER_HORIZONTAL);
                statusCol.addView(buildStatusIcon("✕", R.color.error));
                statusCol.addView(buildStatusLabel(
                        context.getString(R.string.review_option_yours_label), R.color.error));
                inner.addView(statusCol);
            } else if (isThis) {
                inner.addView(buildStatusLabel(
                        context.getString(R.string.review_option_yours_label), R.color.primary));
            }

            card.addView(inner);
            container.addView(card);
        }
    }

    private LinearLayout buildVerticalCardBody(int padHDp, int padVDp) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padH = UiUtils.dpToPx(context, padHDp);
        int padV = UiUtils.dpToPx(context, padVDp);
        layout.setPadding(padH, padV, padH, padV);
        return layout;
    }

    private LinearLayout buildLabeledStatementRow(
            String labelText, @Nullable String contentText, boolean matched, boolean wrong
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvLabel = new TextView(context);
        tvLabel.setText(labelText);
        tvLabel.setTextSize(14);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(ContextCompat.getColor(
                context, matched ? R.color.success : (wrong ? R.color.error : R.color.primary)));
        LinearLayout.LayoutParams labelLp = wrapParams();
        labelLp.rightMargin = UiUtils.dpToPx(context, 8);
        tvLabel.setLayoutParams(labelLp);

        row.addView(tvLabel);
        row.addView(KaTeXHelper.createOptionContentView(
                context, contentText, 14, ContextCompat.getColor(context, R.color.text_primary), null));
        return row;
    }

    private LinearLayout buildComparisonStatusRow(
            String userText, @Nullable String keyText, boolean matched, boolean wrong
    ) {
        LinearLayout statusRow = new LinearLayout(context);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = UiUtils.dpToPx(context, 8);
        statusRow.setLayoutParams(statusLp);

        int userColor = matched ? R.color.success : (wrong ? R.color.error : R.color.text_secondary);
        statusRow.addView(buildChipBadge(userText, userColor));

        if (keyText != null) {
            TextView tvKey = buildChipBadge(keyText, R.color.success);
            LinearLayout.LayoutParams keyLp = (LinearLayout.LayoutParams) tvKey.getLayoutParams();
            keyLp.leftMargin = UiUtils.dpToPx(context, 12);
            tvKey.setLayoutParams(keyLp);
            statusRow.addView(tvKey);
        }
        return statusRow;
    }

    private MaterialCardView buildReviewCard(
            boolean isMatchedCorrect,
            boolean isWrong,
            boolean isMissedCorrect,
            boolean isSelectedWithoutKey
    ) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(UiUtils.dpToPx(context, 10));
        card.setCardElevation(UiUtils.dpToPx(context, 1));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = UiUtils.dpToPx(context, 10);
        card.setLayoutParams(cardLp);

        if (isMatchedCorrect || isMissedCorrect) {
            ExamFormatUiHelper.applyOptionCardBorder(card, R.color.answer_correct, R.color.success, 2);
        } else if (isWrong) {
            ExamFormatUiHelper.applyOptionCardBorder(card, R.color.answer_wrong, R.color.error, 2);
        } else if (isSelectedWithoutKey) {
            ExamFormatUiHelper.applyOptionCardBorder(card, R.color.answer_selected, R.color.primary, 2);
        } else {
            ExamFormatUiHelper.applyOptionCardBorder(card, R.color.card_background, R.color.stroke_default, 1);
        }
        return card;
    }

    private TextView buildCaption(String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        return tv;
    }

    private TextView buildValueText(String text, @ColorRes int colorRes) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(16);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(context, colorRes));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiUtils.dpToPx(context, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView buildChipBadge(String text, @ColorRes int colorRes) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(context, colorRes));
        tv.setLayoutParams(wrapParams());
        return tv;
    }

    private TextView buildStatusIcon(String symbol, @ColorRes int colorRes) {
        TextView tv = new TextView(context);
        tv.setText(symbol);
        tv.setTextSize(18);
        tv.setTextColor(ContextCompat.getColor(context, colorRes));
        tv.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = wrapParams();
        lp.leftMargin = UiUtils.dpToPx(context, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView buildStatusLabel(String text, @ColorRes int colorRes) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(11);
        tv.setTextColor(ContextCompat.getColor(context, colorRes));
        LinearLayout.LayoutParams lp = wrapParams();
        lp.leftMargin = UiUtils.dpToPx(context, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static LinearLayout.LayoutParams wrapParams() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
