package com.example.v_sat_compass.ui.history;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.local.LocalExamDataSource;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.ExamHistoryEntry;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.ui.exam.session.ExamReviewActivity;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;

public class ExamHistoryActivity extends AppCompatActivity {

    private static final String TAG = "ExamHistoryActivity";
    private static final String KEY_SUBJECT_FILTER = "history_subject_filter";

    private RecyclerView rvHistory;
    private TextView tvEmpty;
    private ProgressBar progressLoading;
    private TextView tvStatAttempts;
    private TextView tvStatAvgScore;
    private TextView tvStatAccuracy;
    private TextView chipAll;
    private TextView chipMath;
    private TextView chipEnglish;
    private TextView chipPhysics;
    private ExamHistoryAdapter adapter;

    private String currentSubjectFilter = null;
    private boolean skipNextResumeReload = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_exam_history);
        UiInsetsHelper.applyEdgeToEdge(this, findViewById(android.R.id.content));

        rvHistory = findViewById(R.id.rvHistory);
        tvEmpty = findViewById(R.id.tvEmpty);
        progressLoading = findViewById(R.id.progressLoading);
        tvStatAttempts = findViewById(R.id.tvStatAttempts);
        tvStatAvgScore = findViewById(R.id.tvStatAvgScore);
        tvStatAccuracy = findViewById(R.id.tvStatAccuracy);
        chipAll = findViewById(R.id.chipAll);
        chipMath = findViewById(R.id.chipMath);
        chipEnglish = findViewById(R.id.chipEnglish);
        chipPhysics = findViewById(R.id.chipPhysics);

        rvHistory.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ExamHistoryAdapter();
        rvHistory.setAdapter(adapter);
        adapter.setOnReviewClickListener(this::openReview);

        if (savedInstanceState != null) {
            currentSubjectFilter = savedInstanceState.getString(KEY_SUBJECT_FILTER, null);
        }

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        setupChipFilters();
        syncChipUi(currentSubjectFilter);

        loadStats();
        showLoadingState(true);
        loadHistory(currentSubjectFilter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (skipNextResumeReload) {
            skipNextResumeReload = false;
            return;
        }
        loadStats();
        loadHistory(currentSubjectFilter);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_SUBJECT_FILTER, currentSubjectFilter);
    }

    private void setupChipFilters() {
        chipAll.setOnClickListener(v -> selectChip(null));
        chipMath.setOnClickListener(v -> selectChip(getString(R.string.history_filter_math)));
        chipEnglish.setOnClickListener(v -> selectChip(getString(R.string.history_filter_english)));
        chipPhysics.setOnClickListener(v -> selectChip(getString(R.string.history_filter_physics)));
    }

    private void selectChip(String subject) {
        currentSubjectFilter = subject;
        syncChipUi(subject);
        showLoadingState(true);
        loadHistory(subject);
    }

    private void syncChipUi(String subject) {
        UiUtils.applyFilterChipStyle(chipAll, subject == null);
        UiUtils.applyFilterChipStyle(chipMath, getString(R.string.history_filter_math).equals(subject));
        UiUtils.applyFilterChipStyle(chipEnglish, getString(R.string.history_filter_english).equals(subject));
        UiUtils.applyFilterChipStyle(chipPhysics, getString(R.string.history_filter_physics).equals(subject));
    }

    private void showLoadingState(boolean loading) {
        if (progressLoading != null) {
            progressLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        if (loading) {
            rvHistory.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.GONE);
        }
    }

    private void loadStats() {
        ExamHistoryRepository.getInstance().getAll(this, all -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (all == null || all.isEmpty()) {
                tvStatAttempts.setText("0");
                tvStatAvgScore.setText(getString(R.string.history_stat_empty));
                tvStatAccuracy.setText(getString(R.string.history_stat_empty));
                return;
            }
            int totalScore = 0;
            int totalCorrect = 0;
            int totalQuestions = 0;
            for (ExamHistoryEntry e : all) {
                totalScore += e.getScore();
                totalCorrect += e.getCorrectCount();
                totalQuestions += e.getTotalQuestions();
            }
            int avgScore = totalScore / all.size();
            int accuracyPct = totalQuestions > 0 ? (int) (totalCorrect * 100.0 / totalQuestions) : 0;

            tvStatAttempts.setText(String.valueOf(all.size()));
            tvStatAvgScore.setText(String.valueOf(avgScore));
            tvStatAccuracy.setText(accuracyPct + "%");
        });
    }

    private void loadHistory(String subjectFilter) {
        ExamHistoryRepository.getInstance().getBySubject(this, subjectFilter, entries -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            showLoadingState(false);
            if (entries == null || entries.isEmpty()) {
                rvHistory.setVisibility(View.GONE);
                tvEmpty.setVisibility(View.VISIBLE);
                if (subjectFilter == null) {
                    tvEmpty.setText(getString(R.string.history_empty_no_exams));
                } else {
                    tvEmpty.setText(getString(R.string.history_empty_no_filter_results));
                }
            } else {
                tvEmpty.setVisibility(View.GONE);
                rvHistory.setVisibility(View.VISIBLE);
            }
            adapter.setEntries(entries);
        });
    }

    private void openReview(ExamHistoryEntry entry) {
        Exam exam = LocalExamDataSource.getInstance().getExamDetail(this, entry.getExamId());
        if (exam == null) {
            Log.w(TAG, "openReview() exam not found for examId=" + entry.getExamId());
        }
        try {
            Intent intent = new Intent(this, ExamReviewActivity.class);
            intent.putExtra(ExamReviewActivity.EXTRA_EXAM_ID, entry.getExamId());
            intent.putExtra(ExamReviewActivity.EXTRA_SELECTED_ANSWERS_JSON, entry.getSelectedAnswersJson());
            startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "openReview() failed to start ExamReviewActivity", e);
        }
    }
}
