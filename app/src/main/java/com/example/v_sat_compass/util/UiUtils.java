package com.example.v_sat_compass.util;

import android.content.Context;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;

/**
 * Shared Android UI helpers to eliminate duplicated dp conversions, chip styling,
 * programmatic dialog inputs, and null-safe string operations across activities and fragments.
 */
public final class UiUtils {

    private static final int DIALOG_INPUT_BOTTOM_MARGIN_DP = 10;

    private UiUtils() {}

    public static int dpToPx(@Nullable Context context, int dp) {
        if (context == null || context.getResources() == null) {
            return dp;
        }
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    public static int dpToPx(@Nullable View view, int dp) {
        if (view == null) {
            return dp;
        }
        return dpToPx(view.getContext(), dp);
    }

    public static void applyFilterChipStyle(@Nullable TextView chip, boolean selected) {
        if (chip == null) {
            return;
        }
        chip.setBackgroundResource(selected
                ? R.drawable.bg_chip_selected
                : R.drawable.bg_chip_unselected);
        chip.setTextColor(ContextCompat.getColor(
                chip.getContext(),
                selected ? R.color.white : R.color.text_secondary
        ));
    }

    public static EditText createDialogInput(Context context, String hint, int inputType) {
        return createDialogInput(context, hint, "", inputType);
    }

    public static EditText createDialogInput(
            Context context,
            String hint,
            @Nullable String initialValue,
            int inputType
    ) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setText(initialValue != null ? initialValue : "");
        input.setSingleLine(true);
        input.setInputType(inputType);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dpToPx(context, DIALOG_INPUT_BOTTOM_MARGIN_DP);
        input.setLayoutParams(lp);
        return input;
    }

    public static boolean isBlank(@Nullable String s) {
        return s == null || s.trim().isEmpty();
    }

    public static String nonEmpty(@Nullable String s) {
        return s != null ? s : "";
    }

    public static String nonEmpty(@Nullable String s, @Nullable String fallback) {
        if (!isBlank(s)) {
            return s;
        }
        return fallback != null ? fallback : "";
    }

    public static String safeText(@Nullable CharSequence cs) {
        return cs != null ? cs.toString().trim() : "";
    }

    public static String safeText(@Nullable TextView view) {
        return view != null ? safeText(view.getText()) : "";
    }
}
