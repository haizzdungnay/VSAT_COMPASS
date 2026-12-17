package com.example.v_sat_compass.ui.exam.session;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.model.ScoreConstants;
import com.example.v_sat_compass.data.model.TopicStatsResponse;
import com.example.v_sat_compass.data.repository.SessionContentRepository;
import com.example.v_sat_compass.data.repository.StudentStatsRepository;
import com.example.v_sat_compass.databinding.ActivityExamResultBinding;
import com.example.v_sat_compass.ui.admission.AdmissionPredictorActivity;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class ExamResultActivity extends AppCompatActivity {

    private ActivityExamResultBinding binding;

    private long sessionId;
    private long examId;
    private double score;
    private Double rawScore;
    private Double maxRawScore;
    private int correct;
    private int total;
    private int timeSpent;
    private String examSubject;
    private boolean scorePending;
    private boolean scoreReleased;
    private boolean answersReleased;
    private String resultPolicy;
    private String resultAvailableAt;
    private String variantCode;
    private boolean hasRemoteSession;
    private String selectedAnswersJson;
    private String answerPayloadsJson;
    private SessionContentRepository sessionContentRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityExamResultBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        sessionContentRepository = new SessionContentRepository();

        sessionId = getIntent().getLongExtra("session_id", 0L);
        score = getIntent().getDoubleExtra("score", 0);
        if (getIntent().hasExtra("raw_score")) {
            double rawVal = getIntent().getDoubleExtra("raw_score", Double.NaN);
            if (!Double.isNaN(rawVal)) rawScore = rawVal;
        }
        if (getIntent().hasExtra("max_raw_score")) {
            double maxVal = getIntent().getDoubleExtra("max_raw_score", Double.NaN);
            if (!Double.isNaN(maxVal) && maxVal > 0) maxRawScore = maxVal;
        }
        correct = getIntent().getIntExtra("correct", 0);
        total = getIntent().getIntExtra("total", 0);
        timeSpent = getIntent().getIntExtra("time_spent", 0);
        examSubject = getIntent().getStringExtra("exam_subject");
        boolean saveFailed = getIntent().getBooleanExtra("history_save_failed", false);
        scorePending = getIntent().getBooleanExtra("score_pending", false);
        scoreReleased = getIntent().getBooleanExtra("score_released", true);
        answersReleased = getIntent().getBooleanExtra("answers_released", true);
        resultPolicy = getIntent().getStringExtra("result_policy");
        resultAvailableAt = getIntent().getStringExtra("result_available_at");
        variantCode = getIntent().getStringExtra("variant_code");
        hasRemoteSession = getIntent().getBooleanExtra("has_remote_session", false);

        examId = getIntent().getLongExtra("exam_id", 0);
        selectedAnswersJson = getIntent().getStringExtra("selected_answers_json");
        answerPayloadsJson = getIntent().getStringExtra(ExamReviewActivity.EXTRA_ANSWER_PAYLOADS_JSON);

        int minutes = timeSpent / 60;
        int seconds = timeSpent % 60;
        binding.tvTimeSpent.setText(
                String.format(Locale.getDefault(), "%d:%02d", minutes, seconds));

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnBackToList.setOnClickListener(v -> finish());
        binding.btnViewDetail.setOnClickListener(v -> openReview());
        binding.btnPredictAdmission.setOnClickListener(v -> openAdmissionPredictor(score));
        binding.btnRefreshResult.setOnClickListener(v -> refreshSessionResult());

        renderResultState();
        loadWeakTopics();

        // Thông báo khi lưu lịch sử thất bại (storage đầy, permission…)
        if (saveFailed) {
            Snackbar.make(binding.getRoot(),
                    getString(R.string.history_save_error),
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private void renderResultState() {
        if (variantCode != null && !variantCode.trim().isEmpty()) {
            binding.tvVariantBadge.setText("Mã đề: " + variantCode.trim());
            binding.tvVariantBadge.setVisibility(View.VISIBLE);
        } else {
            binding.tvVariantBadge.setVisibility(View.GONE);
        }

        if (scorePending) {
            binding.tvScore.setText("--");
            binding.tvScoreMax.setText("Chờ chấm");
            binding.tvCorrectCount.setText("-/" + total);
            binding.progressScore.setProgress(0);
            binding.btnPredictAdmission.setEnabled(false);
            binding.btnPredictAdmission.setAlpha(0.5f);
            binding.btnViewDetail.setEnabled(true);
            binding.btnViewDetail.setAlpha(1.0f);
            binding.btnViewDetail.setText("Xem lời giải chi tiết");
            binding.cardReleaseNotice.setVisibility(View.GONE);
            renderPendingScoreBanner(examSubject, total);
            return;
        }

        if (!scoreReleased) {
            binding.tvScore.setText("--");
            binding.tvScoreMax.setText("Chờ công bố");
            binding.tvCorrectCount.setText("-/" + total);
            binding.progressScore.setProgress(0);
            binding.btnPredictAdmission.setEnabled(false);
            binding.btnPredictAdmission.setAlpha(0.5f);
            binding.btnViewDetail.setEnabled(false);
            binding.btnViewDetail.setAlpha(0.5f);
            binding.btnViewDetail.setText("Đáp án chưa công bố");
            renderLockedScoreSubjectBanner(examSubject, total);
            showReleaseNoticeCard(
                    "Điểm và đáp án đang được giữ lại",
                    buildPolicyNoticeMessage(false)
            );
            return;
        }

        int displayScore = ScoreConstants.resolveRawScore(rawScore, maxRawScore, score);
        int displayMax = ScoreConstants.resolveMaxScore(maxRawScore);
        binding.tvScore.setText(String.valueOf(displayScore));
        binding.tvScoreMax.setText("/" + displayMax);
        binding.tvCorrectCount.setText(correct + "/" + total);
        int pctProgress = displayMax > 0 ? Math.max(0, Math.min(100, (int) Math.round(displayScore * 100.0 / displayMax))) : (int) Math.round(score);
        binding.progressScore.setProgress(pctProgress);
        binding.btnPredictAdmission.setEnabled(true);
        binding.btnPredictAdmission.setAlpha(1.0f);
        renderSubjectResult(examSubject, correct, total, (int) Math.round(score));

        if (!answersReleased) {
            binding.btnViewDetail.setEnabled(false);
            binding.btnViewDetail.setAlpha(0.5f);
            binding.btnViewDetail.setText("Đáp án chưa được mở");
            showReleaseNoticeCard(
                    "Đã có điểm — Đáp án đang chờ công bố",
                    buildPolicyNoticeMessage(true)
            );
        } else {
            binding.btnViewDetail.setEnabled(true);
            binding.btnViewDetail.setAlpha(1.0f);
            binding.btnViewDetail.setText("Xem lời giải chi tiết");
            binding.cardReleaseNotice.setVisibility(View.GONE);
        }
    }

    private void showReleaseNoticeCard(String title, String body) {
        binding.cardReleaseNotice.setVisibility(View.VISIBLE);
        binding.tvReleaseNoticeTitle.setText(title);
        binding.tvReleaseNoticeBody.setText(body);
        binding.btnRefreshResult.setVisibility(hasRemoteSession && sessionId > 0L ? View.VISIBLE : View.GONE);
        binding.btnRefreshResult.setEnabled(true);
        binding.btnRefreshResult.setText("Kiểm tra lại kết quả");
    }

    private String buildPolicyNoticeMessage(boolean scoreAlreadyReleased) {
        if ("MANUAL".equalsIgnoreCase(resultPolicy)) {
            return scoreAlreadyReleased
                    ? "Giáo viên đã công bố điểm; đáp án chi tiết sẽ mở sau khi giáo viên cho phép."
                    : "Ca thi này áp dụng chế độ công bố thủ công. Vui lòng đợi giáo viên mở kết quả rồi bấm Kiểm tra lại.";
        }
        String suffix = (resultAvailableAt != null && !resultAvailableAt.trim().isEmpty())
                ? " Thời gian dự kiến: " + resultAvailableAt.trim() + "."
                : " Kết quả sẽ tự động mở sau khi ca thi kết thúc.";
        return (scoreAlreadyReleased
                ? "Bạn đã có điểm số; đáp án chi tiết chưa mở trong khung giờ thi."
                : "Điểm số và đáp án được giữ kín đến khi kết thúc khung giờ thi.") + suffix;
    }

    private void refreshSessionResult() {
        if (sessionId <= 0L) return;
        binding.btnRefreshResult.setEnabled(false);
        binding.btnRefreshResult.setText("Đang kiểm tra...");

        sessionContentRepository.getSessionResult(sessionId, new SessionContentRepository.RepositoryCallback<ExamSession>() {
            @Override
            public void onSuccess(ExamSession data) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                scoreReleased = data.isScoreReleased();
                answersReleased = data.isAnswersReleased();
                if (data.getResultPolicy() != null) resultPolicy = data.getResultPolicy();
                if (data.getResultAvailableAt() != null) resultAvailableAt = data.getResultAvailableAt();
                if (data.getVariantCode() != null) variantCode = data.getVariantCode();
                if (data.getTotalQuestions() > 0) total = data.getTotalQuestions();
                if (data.getTimeSpentSeconds() > 0) timeSpent = data.getTimeSpentSeconds();
                if (scoreReleased) {
                    score = data.getScorePercentage();
                    rawScore = data.getRawScore();
                    maxRawScore = data.getMaxRawScore();
                    correct = data.getCorrectAnswers();
                }
                renderResultState();
                String msg = (scoreReleased && answersReleased)
                        ? "Đã cập nhật kết quả và đáp án mới nhất."
                        : (scoreReleased ? "Đã có điểm, đáp án vẫn chưa mở." : "Kết quả vẫn chưa được công bố.");
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
            }

            @Override
            public void onError(SessionContentRepository.SessionContentError error) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                binding.btnRefreshResult.setEnabled(true);
                binding.btnRefreshResult.setText("Kiểm tra lại kết quả");
                Snackbar.make(binding.getRoot(),
                        error.getMessage() != null ? error.getMessage() : "Không thể kiểm tra lại kết quả.",
                        Snackbar.LENGTH_SHORT).show();
            }
        });
    }

    private void renderLockedScoreSubjectBanner(String subject, int totalCount) {
        binding.llSubjectResults.removeAllViews();
        TextView locked = new TextView(this);
        String prefix = subject != null && !subject.trim().isEmpty()
                ? subject + " (" + totalCount + " câu): "
                : "";
        locked.setText(prefix + "Bài làm đã nộp thành công, đang chờ công bố điểm.");
        locked.setTextColor(ContextCompat.getColor(this, R.color.primary));
        locked.setTextSize(15);
        locked.setTypeface(null, android.graphics.Typeface.BOLD);
        binding.llSubjectResults.addView(locked);
    }

    private void openReview() {
        Intent intent = new Intent(this, ExamReviewActivity.class);
        intent.putExtra(ExamReviewActivity.EXTRA_EXAM_ID, examId);
        intent.putExtra(ExamReviewActivity.EXTRA_SELECTED_ANSWERS_JSON, selectedAnswersJson);
        if (answerPayloadsJson != null) {
            intent.putExtra(ExamReviewActivity.EXTRA_ANSWER_PAYLOADS_JSON, answerPayloadsJson);
        }
        startActivity(intent);
    }

    private void openAdmissionPredictor(double scorePercentage) {
        Intent intent = new Intent(this, AdmissionPredictorActivity.class);
        // Quy đổi điểm sang thang 450 (tổng 3 môn V-SAT: 150 x 3)
        double estimated450 = Math.min(450.0, Math.max(0.0, (scorePercentage / 100.0) * 450.0));
        intent.putExtra(AdmissionPredictorActivity.EXTRA_INITIAL_SCORE, estimated450);
        intent.putExtra("vsat_score", estimated450);
        startActivity(intent);
    }

    private void renderPendingScoreBanner(String subject, int total) {
        binding.llSubjectResults.removeAllViews();
        TextView pending = new TextView(this);
        String prefix = subject != null && !subject.trim().isEmpty() ? subject + " (" + total + " câu): " : "";
        pending.setText(prefix + "Đã nộp, chờ đồng bộ để chấm điểm");
        pending.setTextColor(ContextCompat.getColor(this, R.color.primary));
        pending.setTextSize(15);
        pending.setTypeface(null, android.graphics.Typeface.BOLD);
        binding.llSubjectResults.addView(pending);
    }

    private void renderSubjectResult(String subject, int correct, int total, int percentage) {
        binding.llSubjectResults.removeAllViews();
        String label = subject != null && !subject.trim().isEmpty() ? subject : "Chung";
        binding.llSubjectResults.addView(buildMetricRow(label,
                percentage + "% - " + correct + "/" + total + " câu", percentage, R.drawable.progress_primary));
    }

    private void loadWeakTopics() {
        new StudentStatsRepository().loadWeakTopicStats(new StudentStatsRepository.TopicStatsCallback() {
            @Override
            public void onSuccess(List<TopicStatsResponse> topics) {
                renderWeakTopics(topics);
            }

            @Override
            public void onError(String message) {
                renderWeakTopics(new ArrayList<>());
            }
        });
    }

    private void renderWeakTopics(List<TopicStatsResponse> topics) {
        if (binding == null) return;
        binding.llWeakTopics.removeAllViews();
        List<TopicStatsResponse> rows = new ArrayList<>();
        if (topics != null) {
            for (TopicStatsResponse topic : topics) {
                if (topic.getTotal() > 0) rows.add(topic);
            }
        }
        rows.sort(Comparator.comparingInt(TopicStatsResponse::getPercentage));
        if (rows.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Chưa có dữ liệu chủ đề sau bài thi này");
            empty.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            empty.setTextSize(14);
            binding.llWeakTopics.addView(empty);
            return;
        }
        int count = Math.min(3, rows.size());
        for (int i = 0; i < count; i++) {
            TopicStatsResponse topic = rows.get(i);
            String label = topic.getTopicName() != null ? topic.getTopicName() : "Chủ đề";
            binding.llWeakTopics.addView(buildMetricRow(label,
                    topic.getPercentage() + "% - " + topic.getCorrect() + "/" + topic.getTotal() + " câu",
                    topic.getPercentage(), R.drawable.progress_orange));
        }
    }

    private View buildMetricRow(String title, String value, int progress, int progressDrawable) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams containerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        containerLp.bottomMargin = dp(12);
        container.setLayoutParams(containerLp);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tvTitle.setTextSize(14);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvValue = new TextView(this);
        tvValue.setText(value);
        tvValue.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        tvValue.setTextSize(13);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(Math.max(0, Math.min(100, progress)));
        bar.setProgressDrawable(ContextCompat.getDrawable(this, progressDrawable));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
        barLp.topMargin = dp(6);
        bar.setLayoutParams(barLp);

        row.addView(tvTitle);
        row.addView(tvValue);
        container.addView(row);
        container.addView(bar);
        return container;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
