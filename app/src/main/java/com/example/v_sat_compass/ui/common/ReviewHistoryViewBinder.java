package com.example.v_sat_compass.ui.common;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.ReviewAction;
import com.example.v_sat_compass.data.model.question.QuestionReviewResponse;
import com.example.v_sat_compass.util.IsoDateFormatter;
import com.example.v_sat_compass.util.QuestionEnumFormatter;
import com.example.v_sat_compass.util.UiUtils;

import java.util.List;

/**
 * Shared collapsible review-history timeline binder for collaborator detail and admin review screens.
 */
public final class ReviewHistoryViewBinder {

    private final View cardReviewHistory;
    private final View reviewHistoryBody;
    private final ViewGroup containerReviewHistory;
    private boolean expanded = true;

    public ReviewHistoryViewBinder(
            @NonNull View cardReviewHistory,
            @NonNull View reviewHistoryBody,
            @NonNull ViewGroup containerReviewHistory
    ) {
        this.cardReviewHistory = cardReviewHistory;
        this.reviewHistoryBody = reviewHistoryBody;
        this.containerReviewHistory = containerReviewHistory;
        this.cardReviewHistory.setOnClickListener(v -> toggle());
    }

    public void toggle() {
        expanded = !expanded;
        reviewHistoryBody.setVisibility(expanded ? View.VISIBLE : View.GONE);
    }

    public void bind(
            @NonNull Context context,
            @Nullable List<QuestionReviewResponse> reviews,
            boolean hideCardWhenEmpty,
            boolean badgeActionStyle
    ) {
        containerReviewHistory.removeAllViews();
        boolean hasReviews = reviews != null && !reviews.isEmpty();
        if (!hasReviews) {
            if (hideCardWhenEmpty) {
                cardReviewHistory.setVisibility(View.GONE);
                return;
            }
            cardReviewHistory.setVisibility(View.VISIBLE);
            reviewHistoryBody.setVisibility(expanded ? View.VISIBLE : View.GONE);
            containerReviewHistory.addView(secondaryText(context, "Chưa có lịch sử duyệt", 13));
            return;
        }

        cardReviewHistory.setVisibility(View.VISIBLE);
        reviewHistoryBody.setVisibility(expanded ? View.VISIBLE : View.GONE);
        for (QuestionReviewResponse review : reviews) {
            containerReviewHistory.addView(
                    badgeActionStyle
                            ? buildBadgeReviewRow(context, review)
                            : buildAdminReviewRow(context, review)
            );
        }
    }

    private View buildBadgeReviewRow(
            @NonNull Context context,
            @NonNull QuestionReviewResponse review
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        int padV = UiUtils.dpToPx(context, 4);
        row.setPadding(0, padV, 0, padV);

        TextView action = new TextView(context);
        action.setText(resolveActionLabel(context, review.getAction()));
        action.setTextColor(ContextCompat.getColor(context, R.color.white));
        action.setTextSize(12);
        action.setTypeface(action.getTypeface(), Typeface.BOLD);
        int badgePadH = UiUtils.dpToPx(context, 6);
        int badgePadV = UiUtils.dpToPx(context, 3);
        action.setPadding(badgePadH, badgePadV, badgePadH, badgePadV);
        action.setBackgroundColor(ContextCompat.getColor(
                context, QuestionEnumFormatter.reviewActionColorRes(review.getAction())));
        row.addView(action);

        TextView reviewer = secondaryText(
                context,
                context.getString(R.string.cqd_label_reviewer_id,
                        review.getReviewerId() != null ? review.getReviewerId() : 0L),
                14
        );
        reviewer.setPadding(0, UiUtils.dpToPx(context, 4), 0, 0);
        row.addView(reviewer);

        if (!UiUtils.isBlank(review.getComment())) {
            row.addView(secondaryText(context, review.getComment(), 14));
        }
        row.addView(secondaryText(
                context,
                context.getString(R.string.cqd_label_version_reviewed,
                        review.getVersionReviewed() != null ? review.getVersionReviewed() : 0),
                14
        ));
        row.addView(secondaryText(
                context,
                IsoDateFormatter.formatDateTimeMinute(review.getCreatedAt()),
                14
        ));
        return row;
    }

    private View buildAdminReviewRow(
            @NonNull Context context,
            @NonNull QuestionReviewResponse review
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        int padV = UiUtils.dpToPx(context, 8);
        row.setPadding(0, padV, 0, padV);

        TextView action = primaryText(context, resolveActionLabel(context, review.getAction()));
        action.setTextColor(ContextCompat.getColor(
                context, QuestionEnumFormatter.reviewActionColorRes(review.getAction())));
        row.addView(action);

        if (review.getReviewerId() != null) {
            row.addView(secondaryText(
                    context,
                    context.getString(R.string.cqd_label_reviewer_id, review.getReviewerId()),
                    13
            ));
        }
        if (review.getVersionReviewed() != null) {
            row.addView(secondaryText(
                    context,
                    context.getString(R.string.cqd_label_version_reviewed, review.getVersionReviewed()),
                    13
            ));
        }
        if (!UiUtils.isBlank(review.getCreatedAt())) {
            row.addView(secondaryText(
                    context,
                    IsoDateFormatter.formatDateTimeMinute(review.getCreatedAt()),
                    13
            ));
        }
        if (!UiUtils.isBlank(review.getComment())) {
            TextView comment = primaryText(context, review.getComment());
            comment.setPadding(0, UiUtils.dpToPx(context, 4), 0, 0);
            row.addView(comment);
        }
        return row;
    }

    private static String resolveActionLabel(
            @NonNull Context context,
            @Nullable ReviewAction action
    ) {
        int resId = QuestionEnumFormatter.reviewActionLabelRes(action);
        if (resId != 0) {
            return context.getString(resId);
        }
        return action != null ? action.name() : "";
    }

    private static TextView primaryText(@NonNull Context context, @Nullable String value) {
        TextView view = new TextView(context);
        view.setText(UiUtils.nonEmpty(value));
        view.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        view.setTextSize(14);
        return view;
    }

    private static TextView secondaryText(
            @NonNull Context context,
            @Nullable String value,
            float textSizeSp
    ) {
        TextView view = new TextView(context);
        view.setText(UiUtils.nonEmpty(value));
        view.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        view.setTextSize(textSizeSp);
        return view;
    }
}
