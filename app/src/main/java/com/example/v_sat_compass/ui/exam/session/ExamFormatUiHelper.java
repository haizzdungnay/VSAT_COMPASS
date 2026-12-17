package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

/**
 * Shared UI helpers for V-SAT question formatting across {@link ExamSessionActivity},
 * {@link ExamReviewActivity}, and practice screens.
 */
public final class ExamFormatUiHelper {

    private static final String DEFAULT_PASSAGE_TITLE = "NGỮ LIỆU CHUNG / ĐỌC HIỂU";

    private ExamFormatUiHelper() {}

    @NonNull
    public static View createFormatBadge(@NonNull Context context, @Nullable String questionType) {
        if (ExamQuestionMapper.TYPE_TRUE_FALSE.equalsIgnoreCase(questionType)) {
            return createFormatBadge(
                    context,
                    "PHẦN 1: CÂU HỎI ĐÚNG / SAI (4 Ý)",
                    R.color.badge_tf_text,
                    R.color.badge_tf_bg
            );
        }
        if (ExamQuestionMapper.TYPE_MATCHING.equalsIgnoreCase(questionType)) {
            return createFormatBadge(
                    context,
                    "PHẦN 3: GHÉP HỢP (NỐI CẶP)",
                    R.color.badge_match_text,
                    R.color.badge_match_bg
            );
        }
        if (ExamQuestionMapper.isShortAnswerType(questionType)) {
            return createFormatBadge(
                    context,
                    "PHẦN 4: ĐIỀN SỐ / TRẢ LỜI NGẮN",
                    R.color.badge_sa_text,
                    R.color.badge_sa_bg
            );
        }
        return createFormatBadge(
                context,
                "PHẦN 2: TRẮC NGHIỆM 4 LỰA CHỌN",
                R.color.badge_sc_text,
                R.color.badge_sc_bg
        );
    }

    @NonNull
    public static View createFormatBadge(
            @NonNull Context context,
            @NonNull String title,
            @ColorRes int textColorRes,
            @ColorRes int bgColorRes
    ) {
        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextSize(12);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(context, textColorRes));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ContextCompat.getColor(context, bgColorRes));
        bg.setCornerRadius(UiUtils.dpToPx(context, 6));
        tv.setBackground(bg);
        int padH = UiUtils.dpToPx(context, 10);
        int padV = UiUtils.dpToPx(context, 5);
        tv.setPadding(padH, padV, padH, padV);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = UiUtils.dpToPx(context, 12);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static void bindPassageWidget(
            @NonNull Context context,
            @NonNull View passageCard,
            @NonNull TextView tvPassageTitle,
            @NonNull TextView tvPassageText,
            @Nullable WebView wvPassage,
            @Nullable ImageView ivPassageImage,
            @Nullable QuestionGroup group
    ) {
        boolean hasImage = group != null && !UiUtils.isBlank(group.getImageUrl());
        if (group != null && (group.getTitle() != null || group.getPassageText() != null || hasImage)) {
            passageCard.setVisibility(View.VISIBLE);
            String title = !UiUtils.isBlank(group.getTitle())
                    ? group.getTitle()
                    : DEFAULT_PASSAGE_TITLE;
            tvPassageTitle.setText(title);
            String text = group.getPassageText() != null ? group.getPassageText() : "";
            KaTeXHelper.renderOrText(wvPassage, tvPassageText, text);
            if (ivPassageImage != null) {
                AvatarLoader.loadMediaImage(context, ivPassageImage, group.getImageUrl());
            }
        } else {
            passageCard.setVisibility(View.GONE);
            if (ivPassageImage != null) {
                ivPassageImage.setVisibility(View.GONE);
            }
        }
    }

    public static void bindPassageWidget(
            @NonNull Context context,
            @NonNull View passageCard,
            @Nullable WebView wvPassage,
            @Nullable String passageText
    ) {
        if (UiUtils.isBlank(passageText)) {
            passageCard.setVisibility(View.GONE);
            return;
        }
        passageCard.setVisibility(View.VISIBLE);
        if (wvPassage != null) {
            KaTeXHelper.renderMath(wvPassage, passageText);
        }
    }

    @Nullable
    public static MaterialCardView createMatchingLegendCard(
            @NonNull Context context,
            @Nullable List<ExamQuestionModel.MatchingChoiceItem> choices
    ) {
        List<String> lines = ExamQuestionMapper.formatMatchingLegendLines(choices);
        if (lines.isEmpty()) {
            return null;
        }
        MaterialCardView legendCard = new MaterialCardView(context);
        legendCard.setRadius(UiUtils.dpToPx(context, 8));
        legendCard.setCardElevation(0);
        applyOptionCardBorder(legendCard, R.color.surface_legend, R.color.stroke_legend, 1);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardLp.bottomMargin = UiUtils.dpToPx(context, 10);
        legendCard.setLayoutParams(cardLp);

        TextView tvLegend = new TextView(context);
        tvLegend.setText(TextUtils.join("\n", lines));
        tvLegend.setTextSize(13);
        tvLegend.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        int padH = UiUtils.dpToPx(context, 12);
        int padV = UiUtils.dpToPx(context, 10);
        tvLegend.setPadding(padH, padV, padH, padV);
        legendCard.addView(tvLegend);
        return legendCard;
    }

    @NonNull
    public static View wrapOptionContentWithImage(
            @NonNull Context context,
            @NonNull View textView,
            @Nullable String imageUrl
    ) {
        if (UiUtils.isBlank(imageUrl)) {
            return textView;
        }
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        textView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        col.addView(textView);
        addOptionImageIfPresent(context, col, imageUrl, 6);
        return col;
    }

    public static void addOptionImageIfPresent(
            @NonNull Context context,
            @NonNull LinearLayout container,
            @Nullable String imageUrl,
            int topMarginDp
    ) {
        if (UiUtils.isBlank(imageUrl)) {
            return;
        }
        ImageView iv = new ImageView(context);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(UiUtils.dpToPx(context, 160));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        imgLp.topMargin = UiUtils.dpToPx(context, topMarginDp);
        iv.setLayoutParams(imgLp);
        AvatarLoader.loadMediaImage(context, iv, imageUrl);
        container.addView(iv);
    }

    public static void applyOptionCardBorder(
            @NonNull MaterialCardView card,
            @ColorRes int fillColorRes,
            @ColorRes int strokeColorRes,
            int strokeWidthDp
    ) {
        Context context = card.getContext();
        card.setCardBackgroundColor(ContextCompat.getColor(context, fillColorRes));
        card.setStrokeColor(ContextCompat.getColor(context, strokeColorRes));
        card.setStrokeWidth(UiUtils.dpToPx(context, strokeWidthDp));
    }

    public static void clearOptionContainer(@Nullable ViewGroup container) {
        if (container == null) {
            return;
        }
        KaTeXHelper.destroyChildWebViews(container);
        container.removeAllViews();
    }
}
