package com.example.v_sat_compass.ui.exam.session;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.model.ScoreConstants;
import com.example.v_sat_compass.data.model.TopicStatsResponse;
import com.example.v_sat_compass.data.repository.SessionContentRepository;
import com.example.v_sat_compass.data.repository.StudentStatsRepository;
import com.example.v_sat_compass.databinding.ActivityExamResultBinding;
import com.example.v_sat_compass.ui.admission.AdmissionPredictorActivity;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ExamResultActivity extends AppCompatActivity {

    private ActivityExamResultBinding binding;
    private SessionContentRepository sessionContentRepository;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityExamResultBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        sessionContentRepository = new SessionContentRepository();
        readIntentExtras();

        binding.tvTimeSpent.setText(
                String.format(Locale.getDefault(), "%d:%02d", timeSpent / 60, timeSpent % 60));

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnBackToList.setOnClickListener(v -> finish());
        binding.btnViewDetail.setOnClickListener(v -> openReview());
        binding.btnPredictAdmission.setOnClickListener(v -> openAdmissionPredictor(score));
        binding.btnRefreshResult.setOnClickListener(v -> refreshSessionResult());

        renderResultState();
        loadWeakTopics();

        if (getIntent().getBooleanExtra("history_save_failed", false)) {
            Snackbar.make(binding.getRoot(), getString(R.string.history_save_error),
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private void readIntentExtras() {
        Intent intent = getIntent();
        sessionId = intent.getLongExtra("session_id", 0L);
        score = intent.getDoubleExtra("score", 0);
        if (intent.hasExtra("raw_score")) {
            double rawVal = intent.getDoubleExtra("raw_score", Double.NaN);
            if (!Double.isNaN(rawVal)) rawScore = rawVal;
        }
        if (intent.hasExtra("max_raw_score")) {
            double maxVal = intent.getDoubleExtra("max_raw_score", Double.NaN);
            if (!Double.isNaN(maxVal) && maxVal > 0) maxRawScore = maxVal;
        }
        correct = intent.getIntExtra("correct", 0);
        total = intent.getIntExtra("total", 0);
        timeSpent = intent.getIntExtra("time_spent", 0);
        examSubject = intent.getStringExtra("exam_subject");
        scorePending = intent.getBooleanExtra("score_pending", false);
        scoreReleased = intent.getBooleanExtra("score_released", true);
        answersReleased = intent.getBooleanExtra("answers_released", true);
        resultPolicy = intent.getStringExtra("result_policy");
        resultAvailableAt = intent.getStringExtra("result_available_at");
        variantCode = intent.getStringExtra("variant_code");
        hasRemoteSession = intent.getBooleanExtra("has_remote_session", false);
        examId = intent.getLongExtra("exam_id", 0L);
        selectedAnswersJson = intent.getStringExtra("selected_answers_json");
        answerPayloadsJson = intent.getStringExtra(ExamReviewActivity.EXTRA_ANSWER_PAYLOADS_JSON);
    }

    private void renderResultState() {
        if (!UiUtils.isBlank(variantCode)) {
            binding.tvVariantBadge.setText("Mã đề: " + variantCode.trim());
            binding.tvVariantBadge.setVisibility(View.VISIBLE);
        } else {
            binding.tvVariantBadge.setVisibility(View.GONE);
        }

        if (scorePending) {
            bindHiddenScoreHeader("Chờ chấm");
            setActionEnabled(binding.btnPredictAdmission, false);
            setActionEnabled(binding.btnViewDetail, true);
            binding.btnViewDetail.setText("Xem lời giải chi tiết");
            binding.cardReleaseNotice.setVisibility(View.GONE);
            ExamResultViewHelper.renderSubjectStatusBanner(
                    this, binding.llSubjectResults, examSubject, total,
                    "Đã nộp, chờ đồng bộ để chấm điểm");
            return;
        }

        if (!scoreReleased) {
            bindHiddenScoreHeader("Chờ công bố");
            setActionEnabled(binding.btnPredictAdmission, false);
            setActionEnabled(binding.btnViewDetail, false);
            binding.btnViewDetail.setText("Đáp án chưa công bố");
            ExamResultViewHelper.renderSubjectStatusBanner(
                    this, binding.llSubjectResults, examSubject, total,
                    "Bài làm đã nộp thành công, đang chờ công bố điểm.");
            showReleaseNoticeCard(
                    "Điểm và đáp án đang được giữ lại",
                    ExamResultViewHelper.formatResultPolicyNotice(resultPolicy, resultAvailableAt, false));
            return;
        }

        int displayScore = ScoreConstants.resolveRawScore(rawScore, maxRawScore, score);
        int displayMax = ScoreConstants.resolveMaxScore(maxRawScore);
        binding.tvScore.setText(String.valueOf(displayScore));
        binding.tvScoreMax.setText("/" + displayMax);
        binding.tvCorrectCount.setText(correct + "/" + total);
        int pctProgress = displayMax > 0
                ? Math.max(0, Math.min(100, (int) Math.round(displayScore * 100.0 / displayMax)))
                : (int) Math.round(score);
        binding.progressScore.setProgress(pctProgress);
        setActionEnabled(binding.btnPredictAdmission, true);
        ExamResultViewHelper.renderSubjectResult(
                this, binding.llSubjectResults, examSubject, correct, total, (int) Math.round(score));

        if (!answersReleased) {
            setActionEnabled(binding.btnViewDetail, false);
            binding.btnViewDetail.setText("Đáp án chưa được mở");
            showReleaseNoticeCard(
                    "Đã có điểm — Đáp án đang chờ công bố",
                    ExamResultViewHelper.formatResultPolicyNotice(resultPolicy, resultAvailableAt, true));
        } else {
            setActionEnabled(binding.btnViewDetail, true);
            binding.btnViewDetail.setText("Xem lời giải chi tiết");
            binding.cardReleaseNotice.setVisibility(View.GONE);
        }
    }

    private void bindHiddenScoreHeader(String maxLabel) {
        binding.tvScore.setText("--");
        binding.tvScoreMax.setText(maxLabel);
        binding.tvCorrectCount.setText("-/" + total);
        binding.progressScore.setProgress(0);
    }

    private static void setActionEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1.0f : 0.5f);
    }

    private void showReleaseNoticeCard(String title, String body) {
        binding.cardReleaseNotice.setVisibility(View.VISIBLE);
        binding.tvReleaseNoticeTitle.setText(title);
        binding.tvReleaseNoticeBody.setText(body);
        binding.btnRefreshResult.setVisibility(hasRemoteSession && sessionId > 0L ? View.VISIBLE : View.GONE);
        binding.btnRefreshResult.setEnabled(true);
        binding.btnRefreshResult.setText("Kiểm tra lại kết quả");
    }

    private void refreshSessionResult() {
        if (sessionId <= 0L) return;
        binding.btnRefreshResult.setEnabled(false);
        binding.btnRefreshResult.setText("Đang kiểm tra...");

        sessionContentRepository.getSessionResult(sessionId,
                new SessionContentRepository.RepositoryCallback<ExamSession>() {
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
                                : (scoreReleased
                                ? "Đã có điểm, đáp án vẫn chưa mở."
                                : "Kết quả vẫn chưa được công bố.");
                        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        binding.btnRefreshResult.setEnabled(true);
                        binding.btnRefreshResult.setText("Kiểm tra lại kết quả");
                        Snackbar.make(binding.getRoot(),
                                error.getMessage() != null
                                        ? error.getMessage()
                                        : "Không thể kiểm tra lại kết quả.",
                                Snackbar.LENGTH_SHORT).show();
                    }
                });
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
        double estimated450 = Math.min(450.0, Math.max(0.0, (scorePercentage / 100.0) * 450.0));
        intent.putExtra(AdmissionPredictorActivity.EXTRA_INITIAL_SCORE, estimated450);
        startActivity(intent);
    }

    private void loadWeakTopics() {
        new StudentStatsRepository().loadWeakTopicStats(new StudentStatsRepository.TopicStatsCallback() {
            @Override
            public void onSuccess(List<TopicStatsResponse> topics) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                ExamResultViewHelper.renderWeakTopics(ExamResultActivity.this, binding.llWeakTopics, topics);
            }

            @Override
            public void onError(String message) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                ExamResultViewHelper.renderWeakTopics(
                        ExamResultActivity.this, binding.llWeakTopics, new ArrayList<>());
            }
        });
    }
}
