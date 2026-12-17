package com.example.v_sat_compass.ui.common;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.GamificationState;
import com.example.v_sat_compass.data.repository.GamificationRepository;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.card.MaterialCardView;

/**
 * Shared gamification progress card builder and binder for Home and Profile screens.
 */
public final class GamificationCardBinder {

    private static final int PROFILE_XP_PER_LEVEL = 500;

    private final boolean dailyChallengeMode;
    private final TextView tvStreak;
    private final TextView tvLevel;
    private final TextView tvXp;
    private final TextView tvFooter;
    private final ProgressBar progressBar;

    private GamificationCardBinder(
            boolean dailyChallengeMode,
            TextView tvStreak,
            TextView tvLevel,
            TextView tvXp,
            TextView tvFooter,
            ProgressBar progressBar
    ) {
        this.dailyChallengeMode = dailyChallengeMode;
        this.tvStreak = tvStreak;
        this.tvLevel = tvLevel;
        this.tvXp = tvXp;
        this.tvFooter = tvFooter;
        this.progressBar = progressBar;
    }

    @NonNull
    public static GamificationCardBinder attachHomeCard(
            @NonNull Context context,
            @NonNull ViewGroup parent,
            int insertIndex
    ) {
        MaterialCardView card = buildCard(context, 2, 16, 12);
        LinearLayout content = buildContent(context, 16, 14);
        card.addView(content);

        content.addView(buildText(
                context,
                context.getString(R.string.home_motivation_title),
                16,
                true,
                R.color.text_primary
        ));

        LinearLayout row = buildMetricsRow(context);
        content.addView(row);

        TextView tvStreak = addMetric(context, row, context.getString(R.string.home_streak_label));
        TextView tvLevel = addMetric(context, row, context.getString(R.string.home_level_label));
        TextView tvXp = addMetric(context, row, context.getString(R.string.home_xp_label));

        TextView tvFooter = buildText(
                context,
                context.getString(
                        R.string.home_daily_challenge_progress,
                        0,
                        GamificationRepository.DAILY_CHALLENGE_TARGET
                ),
                13,
                false,
                R.color.text_secondary
        );
        content.addView(tvFooter);

        ProgressBar progressBar = buildProgressBar(
                context,
                GamificationRepository.DAILY_CHALLENGE_TARGET
        );
        content.addView(progressBar);

        parent.addView(card, insertIndex);
        return new GamificationCardBinder(true, tvStreak, tvLevel, tvXp, tvFooter, progressBar);
    }

    @NonNull
    public static GamificationCardBinder attachProfileCard(
            @NonNull Context context,
            @NonNull ViewGroup parent,
            int insertIndex
    ) {
        MaterialCardView card = buildCard(context, 1, 0, 12);
        LinearLayout content = buildContent(context, 16, 16);
        card.addView(content);

        content.addView(buildText(context, "Tiến trình học tập", 16, true, R.color.text_primary));

        LinearLayout row = buildMetricsRow(context);
        content.addView(row);

        TextView tvLevel = addMetric(context, row, context.getString(R.string.home_level_label));
        TextView tvXp = addMetric(context, row, context.getString(R.string.home_xp_label));
        TextView tvStreak = addMetric(context, row, context.getString(R.string.home_streak_label));

        TextView tvFooter = buildText(
                context,
                "Còn " + PROFILE_XP_PER_LEVEL + " XP để lên cấp tiếp theo",
                13,
                false,
                R.color.text_secondary
        );
        content.addView(tvFooter);

        ProgressBar progressBar = buildProgressBar(context, PROFILE_XP_PER_LEVEL);
        content.addView(progressBar);

        parent.addView(card, insertIndex);
        return new GamificationCardBinder(false, tvStreak, tvLevel, tvXp, tvFooter, progressBar);
    }

    public void bind(@NonNull Context context, @Nullable GamificationState state) {
        if (state == null) {
            return;
        }
        tvStreak.setText(String.valueOf(state.getCurrentStreak()));
        tvLevel.setText(String.valueOf(state.getLevel()));
        tvXp.setText(String.valueOf(state.getTotalXp()));

        if (dailyChallengeMode) {
            int progress = Math.max(
                    0,
                    Math.min(GamificationRepository.DAILY_CHALLENGE_TARGET, state.getChallengeProgress())
            );
            tvFooter.setText(state.isChallengeCompleted()
                    ? context.getString(R.string.home_daily_challenge_done)
                    : context.getString(
                            R.string.home_daily_challenge_progress,
                            progress,
                            GamificationRepository.DAILY_CHALLENGE_TARGET
                    ));
            progressBar.setProgress(progress);
        } else {
            progressBar.setProgress(state.getXpIntoLevel());
            tvFooter.setText("Còn " + state.getXpToNextLevel() + " XP để lên cấp tiếp theo");
        }
    }

    private static MaterialCardView buildCard(
            @NonNull Context context,
            int elevationDp,
            int horizontalMarginDp,
            int bottomMarginDp
    ) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(UiUtils.dpToPx(context, 12));
        card.setCardElevation(UiUtils.dpToPx(context, elevationDp));
        card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_background));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        int marginH = UiUtils.dpToPx(context, horizontalMarginDp);
        lp.setMargins(marginH, 0, marginH, UiUtils.dpToPx(context, bottomMarginDp));
        card.setLayoutParams(lp);
        return card;
    }

    private static LinearLayout buildContent(
            @NonNull Context context,
            int padHDp,
            int padVDp
    ) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int h = UiUtils.dpToPx(context, padHDp);
        int v = UiUtils.dpToPx(context, padVDp);
        content.setPadding(h, v, h, v);
        return content;
    }

    private static LinearLayout buildMetricsRow(@NonNull Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, UiUtils.dpToPx(context, 10), 0, UiUtils.dpToPx(context, 8));
        return row;
    }

    private static TextView addMetric(
            @NonNull Context context,
            @NonNull LinearLayout row,
            @NonNull String label
    ) {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        ));
        TextView value = buildText(context, "0", 20, true, R.color.primary);
        TextView caption = buildText(context, label, 11, false, R.color.text_secondary);
        col.addView(value);
        col.addView(caption);
        row.addView(col);
        return value;
    }

    private static ProgressBar buildProgressBar(@NonNull Context context, int max) {
        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(max);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiUtils.dpToPx(context, 6)
        );
        lp.topMargin = UiUtils.dpToPx(context, 6);
        bar.setLayoutParams(lp);
        return bar;
    }

    private static TextView buildText(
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
