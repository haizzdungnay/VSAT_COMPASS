package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Renders all four V-SAT exam formats ({@code TRUE_FALSE}, {@code SINGLE_CHOICE},
 * {@code MATCHING}, {@code SHORT_ANSWER}) from a unified {@link ExamQuestionModel}.
 */
public class ExamQuestionOptionRenderer {

    public interface OptionInteractionListener {
        void onSingleChoiceSelected(long questionId, @Nullable Long optionId);
        void onTrueFalseSelected(long questionId, @Nullable Long optionId, @NonNull String propKey, boolean value);
        void onMatchingSelected(long questionId, @Nullable Long optionId, @NonNull String itemKey, @NonNull String choiceKey);
        void onShortAnswerTextChanged(long questionId, @NonNull String rawText);
        void onShortAnswerSaveClicked(long questionId, @NonNull String rawText, @NonNull MaterialButton saveButton);
    }

    private final Context context;
    private final OptionInteractionListener listener;

    public ExamQuestionOptionRenderer(
            @NonNull Context context,
            @NonNull OptionInteractionListener listener
    ) {
        this.context = context;
        this.listener = listener;
    }

    public void render(
            @NonNull LinearLayout container,
            @Nullable ExamQuestionModel model,
            @NonNull ExamSessionStateStore state
    ) {
        ExamFormatUiHelper.clearOptionContainer(container);
        if (model == null) return;

        String qType = model.getQuestionType();
        container.addView(ExamFormatUiHelper.createFormatBadge(context, qType));

        if (ExamQuestionMapper.isShortAnswerType(qType)) {
            renderShortAnswer(container, model.getId(), state.getShortAnswers().get(model.getId()));
        } else if (ExamQuestionMapper.TYPE_TRUE_FALSE.equalsIgnoreCase(qType)) {
            renderTrueFalse(container, model, state.getTrueFalseAnswers().get(model.getId()));
        } else if (ExamQuestionMapper.TYPE_MATCHING.equalsIgnoreCase(qType)) {
            renderMatching(container, model, state.getMatchingAnswers().get(model.getId()));
        } else {
            renderSingleChoice(container, model, state.getSelectedAnswers().get(model.getId()));
        }
    }

    private void renderTrueFalse(
            LinearLayout container, ExamQuestionModel model, @Nullable Map<String, Boolean> currentTf
    ) {
        List<ExamQuestionModel.OptionItem> opts = model.getOptions();
        if (opts.isEmpty()) return;
        Map<String, Boolean> answers = currentTf != null ? currentTf : Collections.emptyMap();
        long questionId = model.getId();
        int padH = UiUtils.dpToPx(context, 12);
        int padV = UiUtils.dpToPx(context, 10);

        for (ExamQuestionModel.OptionItem opt : opts) {
            String label = opt.getLabel();
            String propKey = label.toLowerCase(Locale.ROOT);
            Boolean currentVal = answers.get(propKey);

            MaterialCardView card = buildBaseCard(8, 8);
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(padH, padV, padH, padV);

            String stmtText = label + ") " + UiUtils.nonEmpty(opt.getText());
            row.addView(KaTeXHelper.createOptionContentView(
                    context, stmtText, 13, ContextCompat.getColor(context, R.color.text_primary), null));

            TextView btnDung = buildTogglePill(
                    "Đúng", Boolean.TRUE.equals(currentVal), R.color.success, R.color.answer_correct);
            LinearLayout.LayoutParams dungLp = (LinearLayout.LayoutParams) btnDung.getLayoutParams();
            dungLp.leftMargin = UiUtils.dpToPx(context, 6);
            dungLp.rightMargin = UiUtils.dpToPx(context, 6);
            btnDung.setLayoutParams(dungLp);
            btnDung.setOnClickListener(v ->
                    listener.onTrueFalseSelected(questionId, opt.getId(), propKey, true));
            row.addView(btnDung);

            TextView btnSai = buildTogglePill(
                    "Sai", Boolean.FALSE.equals(currentVal), R.color.error, R.color.answer_wrong);
            btnSai.setOnClickListener(v ->
                    listener.onTrueFalseSelected(questionId, opt.getId(), propKey, false));
            row.addView(btnSai);

            card.addView(row);
            container.addView(card);
        }
    }

    private void renderMatching(
            LinearLayout container, ExamQuestionModel model, @Nullable Map<String, String> currentMatch
    ) {
        List<String> choiceKeys = ExamQuestionMapper.resolveMatchingChoiceKeys(model);
        MaterialCardView legendCard = ExamFormatUiHelper.createMatchingLegendCard(
                context, model.getMatchingChoices());
        if (legendCard != null) container.addView(legendCard);

        List<ExamQuestionModel.OptionItem> opts = model.getOptions();
        if (opts.isEmpty()) return;
        Map<String, String> answers = currentMatch != null ? currentMatch : Collections.emptyMap();
        long questionId = model.getId();
        int padH = UiUtils.dpToPx(context, 12);
        int padV = UiUtils.dpToPx(context, 10);

        for (int i = 0; i < opts.size(); i++) {
            ExamQuestionModel.OptionItem opt = opts.get(i);
            String itemKey = String.valueOf(i + 1);
            String selectedChoice = answers.get(itemKey);

            MaterialCardView card = buildBaseCard(8, 8);
            LinearLayout inner = new LinearLayout(context);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(padH, padV, padH, padV);

            String itemText = itemKey + ". " + UiUtils.nonEmpty(opt.getText());
            if (KaTeXHelper.containsMath(itemText)) {
                LinearLayout mathRow = new LinearLayout(context);
                mathRow.setOrientation(LinearLayout.HORIZONTAL);
                mathRow.addView(KaTeXHelper.createOptionContentView(
                        context, itemText, 13, ContextCompat.getColor(context, R.color.text_primary), null));
                inner.addView(mathRow);
            } else {
                TextView tvItem = new TextView(context);
                tvItem.setText(itemText);
                tvItem.setTextSize(13);
                tvItem.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
                inner.addView(tvItem);
            }

            LinearLayout chipsRow = new LinearLayout(context);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            chipsRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams chipsLp = matchWrapParams();
            chipsLp.topMargin = UiUtils.dpToPx(context, 6);
            chipsRow.setLayoutParams(chipsLp);

            TextView tvPrompt = new TextView(context);
            tvPrompt.setText("Ghép với: ");
            tvPrompt.setTextSize(11);
            tvPrompt.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
            chipsRow.addView(tvPrompt);

            for (String choiceKey : choiceKeys) {
                TextView btnChip = buildChoiceChip(choiceKey, choiceKey.equalsIgnoreCase(selectedChoice));
                btnChip.setOnClickListener(v ->
                        listener.onMatchingSelected(questionId, opt.getId(), itemKey, choiceKey));
                chipsRow.addView(btnChip);
            }

            inner.addView(chipsRow);
            card.addView(inner);
            container.addView(card);
        }
    }

    private void renderShortAnswer(LinearLayout container, long questionId, @Nullable String currentVal) {
        MaterialCardView card = buildBaseCard(10, 10);
        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtils.dpToPx(context, 14);
        inner.setPadding(pad, pad, pad, pad);

        TextView tvTitle = new TextView(context);
        tvTitle.setText("Nhập kết quả hoặc đáp án của bạn:");
        tvTitle.setTextSize(14);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        inner.addView(tvTitle);

        EditText etAnswer = new EditText(context);
        etAnswer.setHint("Ví dụ: 37 hoặc 7.44…");
        etAnswer.setTextSize(15);
        etAnswer.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        etAnswer.setHintTextColor(ContextCompat.getColor(context, R.color.text_hint));
        etAnswer.setSingleLine(true);
        etAnswer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ContextCompat.getColor(context, R.color.surface_subtle));
        bg.setCornerRadius(UiUtils.dpToPx(context, 8));
        bg.setStroke(UiUtils.dpToPx(context, 1), ContextCompat.getColor(context, R.color.stroke_default));
        etAnswer.setBackground(bg);
        int etPadH = UiUtils.dpToPx(context, 12);
        int etPadV = UiUtils.dpToPx(context, 10);
        etAnswer.setPadding(etPadH, etPadV, etPadH, etPadV);
        if (currentVal != null) etAnswer.setText(currentVal);

        LinearLayout.LayoutParams etLp = matchWrapParams();
        etLp.topMargin = UiUtils.dpToPx(context, 8);
        etLp.bottomMargin = UiUtils.dpToPx(context, 12);
        etAnswer.setLayoutParams(etLp);
        etAnswer.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                listener.onShortAnswerTextChanged(questionId, s != null ? s.toString() : "");
            }
        });
        inner.addView(etAnswer);

        MaterialButton btnSave = new MaterialButton(context);
        btnSave.setText(!UiUtils.isBlank(currentVal) ? "Cập nhật đáp án" : "Lưu đáp án");
        btnSave.setCornerRadius(UiUtils.dpToPx(context, 8));
        btnSave.setBackgroundColor(ContextCompat.getColor(context, R.color.primary));
        btnSave.setTextColor(ContextCompat.getColor(context, R.color.white));
        btnSave.setOnClickListener(v -> {
            String raw = etAnswer.getText() != null ? etAnswer.getText().toString() : "";
            listener.onShortAnswerSaveClicked(questionId, raw, btnSave);
        });
        inner.addView(btnSave);

        card.addView(inner);
        container.addView(card);
    }

    private void renderSingleChoice(
            LinearLayout container, ExamQuestionModel model, @Nullable Long alreadySelected
    ) {
        List<ExamQuestionModel.OptionItem> opts = model.getOptions();
        if (opts.isEmpty()) return;
        long questionId = model.getId();
        int gutter = UiUtils.dpToPx(context, 5);

        for (int i = 0; i < opts.size(); i += 2) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = matchWrapParams();
            rowLp.bottomMargin = UiUtils.dpToPx(context, 10);
            row.setLayoutParams(rowLp);

            MaterialCardView leftCard = buildSingleChoiceCard(opts.get(i), questionId, alreadySelected);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            leftLp.rightMargin = gutter;
            leftCard.setLayoutParams(leftLp);
            row.addView(leftCard);

            View rightView = (i + 1 < opts.size())
                    ? buildSingleChoiceCard(opts.get(i + 1), questionId, alreadySelected)
                    : new View(context);
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            rightLp.leftMargin = gutter;
            rightView.setLayoutParams(rightLp);
            row.addView(rightView);

            container.addView(row);
        }
    }

    private MaterialCardView buildSingleChoiceCard(
            ExamQuestionModel.OptionItem option, long questionId, @Nullable Long alreadySelected
    ) {
        Long optionId = option.getId();
        boolean isSelected = optionId != null && optionId.equals(alreadySelected);

        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(UiUtils.dpToPx(context, 10));
        card.setCardElevation(UiUtils.dpToPx(context, isSelected ? 3 : 1));
        ExamFormatUiHelper.applyOptionCardBorder(
                card,
                isSelected ? R.color.answer_selected : R.color.card_background,
                isSelected ? R.color.primary : R.color.stroke_default,
                isSelected ? 2 : 1);
        card.setTag(optionId);

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(UiUtils.dpToPx(context, 12), UiUtils.dpToPx(context, 14),
                UiUtils.dpToPx(context, 12), UiUtils.dpToPx(context, 14));

        TextView tvLabel = new TextView(context);
        tvLabel.setText(option.getLabel() + ".");
        tvLabel.setTextSize(15);
        tvLabel.setTextColor(ContextCompat.getColor(
                context, isSelected ? R.color.primary : R.color.text_secondary));
        tvLabel.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams labelLp = wrapParams();
        labelLp.rightMargin = UiUtils.dpToPx(context, 8);
        tvLabel.setLayoutParams(labelLp);

        View contentView = KaTeXHelper.createOptionContentView(
                context, option.getText(), 14, ContextCompat.getColor(context, R.color.text_primary), card);
        inner.addView(tvLabel);
        inner.addView(ExamFormatUiHelper.wrapOptionContentWithImage(
                context, contentView, option.getImageUrl()));

        if (isSelected) {
            TextView tvCheck = new TextView(context);
            tvCheck.setText("✓");
            tvCheck.setTextSize(16);
            tvCheck.setTextColor(ContextCompat.getColor(context, R.color.primary));
            tvCheck.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams checkLp = wrapParams();
            checkLp.leftMargin = UiUtils.dpToPx(context, 6);
            tvCheck.setLayoutParams(checkLp);
            inner.addView(tvCheck);
        }

        card.addView(inner);
        card.setOnClickListener(v -> listener.onSingleChoiceSelected(questionId, optionId));
        return card;
    }

    private MaterialCardView buildBaseCard(int radiusDp, int bottomMarginDp) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(UiUtils.dpToPx(context, radiusDp));
        card.setCardElevation(UiUtils.dpToPx(context, 1));
        ExamFormatUiHelper.applyOptionCardBorder(
                card, R.color.card_background, R.color.stroke_default, 1);
        LinearLayout.LayoutParams cardLp = matchWrapParams();
        cardLp.bottomMargin = UiUtils.dpToPx(context, bottomMarginDp);
        card.setLayoutParams(cardLp);
        return card;
    }

    private TextView buildTogglePill(
            String text, boolean active, @ColorRes int activeColorRes, @ColorRes int inactiveBgRes
    ) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setTextSize(12);
        btn.setGravity(Gravity.CENTER);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setTextColor(ContextCompat.getColor(context, active ? R.color.white : activeColorRes));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ContextCompat.getColor(context, active ? activeColorRes : inactiveBgRes));
        bg.setCornerRadius(UiUtils.dpToPx(context, 6));
        btn.setBackground(bg);
        int padH = UiUtils.dpToPx(context, 12);
        int padV = UiUtils.dpToPx(context, 6);
        btn.setPadding(padH, padV, padH, padV);
        btn.setLayoutParams(wrapParams());
        return btn;
    }

    private TextView buildChoiceChip(String choiceKey, boolean chosen) {
        TextView btnChip = new TextView(context);
        btnChip.setText(choiceKey);
        btnChip.setTextSize(12);
        btnChip.setGravity(Gravity.CENTER);
        btnChip.setTypeface(null, Typeface.BOLD);
        btnChip.setTextColor(ContextCompat.getColor(
                context, chosen ? R.color.white : R.color.chip_choice_text));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ContextCompat.getColor(
                context, chosen ? R.color.primary : R.color.chip_choice_bg));
        bg.setCornerRadius(UiUtils.dpToPx(context, 6));
        btnChip.setBackground(bg);
        int padH = UiUtils.dpToPx(context, 12);
        int padV = UiUtils.dpToPx(context, 4);
        btnChip.setPadding(padH, padV, padH, padV);
        LinearLayout.LayoutParams chipLp = wrapParams();
        chipLp.rightMargin = UiUtils.dpToPx(context, 8);
        btnChip.setLayoutParams(chipLp);
        return btnChip;
    }

    private static LinearLayout.LayoutParams matchWrapParams() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams wrapParams() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
