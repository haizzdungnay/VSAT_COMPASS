package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.TopicStatsResponse;
import com.example.v_sat_compass.util.UiUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure policy-notice formatting and metric-row rendering helpers for {@link ExamResultActivity}.
 */
public final class ExamResultViewHelper {

    private ExamResultViewHelper() {}

    @NonNull
    public static String formatResultPolicyNotice(
            @Nullable String policy,
            @Nullable String availableAt,
            boolean scoreAlreadyReleased
    ) {
        if ("MANUAL".equalsIgnoreCase(policy)) {
            return scoreAlreadyReleased
                    ? "Giáo viên đã công bố điểm; đáp án chi tiết sẽ mở sau khi giáo viên cho phép."
                    : "Ca thi này áp dụng chế độ công bố thủ công. Vui lòng đợi giáo viên mở kết quả rồi bấm Kiểm tra lại.";
        }
        String suffix = !UiUtils.isBlank(availableAt)
                ? " Thời gian dự kiến: " + availableAt.trim() + "."
                : " Kết quả sẽ tự động mở sau khi ca thi kết thúc.";
        return (scoreAlreadyReleased
                ? "Bạn đã có điểm số; đáp án chi tiết chưa mở trong khung giờ thi."
                : "Điểm số và đáp án được giữ kín đến khi kết thúc khung giờ thi.") + suffix;
    }

    public static void renderSubjectStatusBanner(
            @NonNull Context context,
            @NonNull LinearLayout container,
            @Nullable String subject,
            int totalCount,
            @NonNull String statusMessage
    ) {
        container.removeAllViews();
        TextView banner = new TextView(context);
        String prefix = !UiUtils.isBlank(subject) ? subject + " (" + totalCount + " câu): " : "";
        banner.setText(prefix + statusMessage);
        banner.setTextColor(ContextCompat.getColor(context, R.color.primary));
        banner.setTextSize(15);
        banner.setTypeface(null, Typeface.BOLD);
        container.addView(banner);
    }

    public static void renderSubjectResult(
            @NonNull Context context,
            @NonNull LinearLayout container,
            @Nullable String subject,
            int correctCount,
            int totalCount,
            int percentage
    ) {
        container.removeAllViews();
        String label = !UiUtils.isBlank(subject) ? subject : "Chung";
        container.addView(buildMetricRow(
                context,
                label,
                percentage + "% - " + correctCount + "/" + totalCount + " câu",
                percentage,
                R.drawable.progress_primary
        ));
    }

    public static void renderWeakTopics(
            @NonNull Context context,
            @NonNull LinearLayout container,
            @Nullable List<TopicStatsResponse> topics
    ) {
        container.removeAllViews();
        List<TopicStatsResponse> rows = new ArrayList<>();
        if (topics != null) {
            for (TopicStatsResponse topic : topics) {
                if (topic.getTotal() > 0) rows.add(topic);
            }
        }
        rows.sort(Comparator.comparingInt(TopicStatsResponse::getPercentage));
        if (rows.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText("Chưa có dữ liệu chủ đề sau bài thi này");
            empty.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
            empty.setTextSize(14);
            container.addView(empty);
            return;
        }
        int count = Math.min(3, rows.size());
        for (int i = 0; i < count; i++) {
            TopicStatsResponse topic = rows.get(i);
            String label = topic.getTopicName() != null ? topic.getTopicName() : "Chủ đề";
            container.addView(buildMetricRow(
                    context,
                    label,
                    topic.getPercentage() + "% - " + topic.getCorrect() + "/" + topic.getTotal() + " câu",
                    topic.getPercentage(),
                    R.drawable.progress_orange
            ));
        }
    }

    @NonNull
    public static View buildMetricRow(
            @NonNull Context context,
            @NonNull String title,
            @NonNull String value,
            int progress,
            @DrawableRes int progressDrawable
    ) {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams containerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        containerLp.bottomMargin = UiUtils.dpToPx(context, 12);
        container.setLayoutParams(containerLp);

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        tvTitle.setTextSize(14);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvValue = new TextView(context);
        tvValue.setText(value);
        tvValue.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        tvValue.setTextSize(13);

        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(Math.max(0, Math.min(100, progress)));
        bar.setProgressDrawable(ContextCompat.getDrawable(context, progressDrawable));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiUtils.dpToPx(context, 6));
        barLp.topMargin = UiUtils.dpToPx(context, 6);
        bar.setLayoutParams(barLp);

        row.addView(tvTitle);
        row.addView(tvValue);
        container.addView(row);
        container.addView(bar);
        return container;
    }
}
