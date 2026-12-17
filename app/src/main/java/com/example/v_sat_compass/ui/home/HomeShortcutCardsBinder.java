package com.example.v_sat_compass.ui.home;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.ui.admission.AdmissionPredictorActivity;
import com.example.v_sat_compass.ui.flashcards.FlashcardReviewActivity;
import com.example.v_sat_compass.ui.progress.ProgressActivity;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.card.MaterialCardView;

/**
 * Builds and updates the 3 feature shortcut cards (Flashcards, Progress, Admission Predictor)
 * displayed on the student Home screen.
 */
public final class HomeShortcutCardsBinder {

    private final TextView tvFlashcardDueValue;

    private HomeShortcutCardsBinder(TextView tvFlashcardDueValue) {
        this.tvFlashcardDueValue = tvFlashcardDueValue;
    }

    @NonNull
    public static HomeShortcutCardsBinder attach(
            @NonNull Context context,
            @NonNull ViewGroup parent,
            int insertIndex
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        int marginH = UiUtils.dpToPx(context, 16);
        rowLp.setMargins(marginH, 0, marginH, UiUtils.dpToPx(context, 12));
        row.setLayoutParams(rowLp);

        int gap = UiUtils.dpToPx(context, 4);
        TextView[] flashcardValueRef = new TextView[1];

        MaterialCardView flashcards = buildShortcutCard(
                context,
                context.getString(R.string.home_shortcut_flashcards),
                context.getString(R.string.home_shortcut_flashcards_sub),
                context.getString(R.string.home_shortcut_flashcards_count, 0),
                R.color.primary,
                0,
                gap,
                flashcardValueRef
        );
        flashcards.setOnClickListener(v ->
                context.startActivity(new Intent(context, FlashcardReviewActivity.class)));

        MaterialCardView progress = buildShortcutCard(
                context,
                context.getString(R.string.home_shortcut_progress),
                context.getString(R.string.home_shortcut_progress_sub),
                context.getString(R.string.home_shortcut_progress_action),
                R.color.info,
                gap,
                gap,
                null
        );
        progress.setOnClickListener(v ->
                context.startActivity(new Intent(context, ProgressActivity.class)));

        MaterialCardView admission = buildShortcutCard(
                context,
                context.getString(R.string.home_shortcut_admission),
                context.getString(R.string.home_shortcut_admission_sub),
                context.getString(R.string.home_shortcut_admission_action),
                R.color.teal_accent,
                gap,
                0,
                null
        );
        admission.setOnClickListener(v ->
                context.startActivity(new Intent(context, AdmissionPredictorActivity.class)));

        row.addView(flashcards);
        row.addView(progress);
        row.addView(admission);
        parent.addView(row, insertIndex);

        return new HomeShortcutCardsBinder(flashcardValueRef[0]);
    }

    public void updateFlashcardDueCount(@NonNull Context context, int count) {
        if (tvFlashcardDueValue != null) {
            tvFlashcardDueValue.setText(context.getString(R.string.home_shortcut_flashcards_count, count));
        }
    }

    private static MaterialCardView buildShortcutCard(
            @NonNull Context context,
            @NonNull String titleText,
            @NonNull String captionText,
            @NonNull String valueText,
            @ColorRes int valueColorRes,
            int marginStart,
            int marginEnd,
            TextView[] valueOut
    ) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(UiUtils.dpToPx(context, 12));
        card.setCardElevation(UiUtils.dpToPx(context, 2));
        card.setClickable(true);
        card.setFocusable(true);
        card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_background));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cardLp.setMargins(marginStart, 0, marginEnd, 0);
        card.setLayoutParams(cardLp);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtils.dpToPx(context, 12);
        content.setPadding(pad, pad, pad, pad);
        card.addView(content);

        content.addView(makeText(context, titleText, 14, true, R.color.text_primary));

        TextView caption = makeText(context, captionText, 11, false, R.color.text_secondary);
        caption.setPadding(0, UiUtils.dpToPx(context, 2), 0, 0);
        content.addView(caption);

        TextView value = makeText(context, valueText, 15, true, valueColorRes);
        value.setPadding(0, UiUtils.dpToPx(context, 8), 0, 0);
        content.addView(value);

        if (valueOut != null && valueOut.length > 0) {
            valueOut[0] = value;
        }
        return card;
    }

    private static TextView makeText(
            @NonNull Context context,
            @NonNull String value,
            int sp,
            boolean bold,
            @ColorRes int colorRes
    ) {
        TextView tv = new TextView(context);
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(ContextCompat.getColor(context, colorRes));
        if (bold) {
            tv.setTypeface(null, Typeface.BOLD);
        }
        return tv;
    }
}
