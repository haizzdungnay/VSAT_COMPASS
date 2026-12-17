package com.example.v_sat_compass.ui.home;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.ExamHistoryEntry;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.databinding.FragmentHomeBinding;

import java.util.List;

/**
 * Binds student exam-history summary statistics and the "Continue Practice" card on Home.
 */
final class HomeStatsBinder {

    interface OnExamSelectedListener {
        void onSelectExam(long examId);
    }

    private HomeStatsBinder() {}

    static void bindStats(
            @NonNull Context context,
            @NonNull FragmentHomeBinding binding,
            @NonNull ExamHistoryRepository.HistoryStats stats
    ) {
        binding.tvTotalExams.setText(String.valueOf(stats.totalAttempts));
        binding.progressScore.setProgress(stats.avgScore);
        binding.tvScoreValue.setText(String.valueOf(stats.avgScore));

        if (stats.totalAttempts > 0) {
            binding.tvAvgScore.setText(String.valueOf(stats.avgScore));
            long totalMins = stats.totalTimeSeconds / 60;
            if (totalMins < 60) {
                binding.tvTotalTime.setText(context.getString(R.string.home_stats_time_minutes, totalMins));
            } else {
                binding.tvTotalTime.setText(context.getString(
                        R.string.home_stats_time_hours, totalMins / 60, totalMins % 60));
            }
        } else {
            binding.tvAvgScore.setText(context.getString(R.string.home_stats_score_empty));
            binding.tvTotalTime.setText(context.getString(R.string.home_stats_time_zero));
        }
    }

    static void bindRecentContinueCard(
            @NonNull FragmentHomeBinding binding,
            @Nullable List<ExamHistoryEntry> recent,
            @NonNull OnExamSelectedListener listener
    ) {
        if (recent == null || recent.isEmpty()) {
            binding.tvPracticeHeader.setVisibility(View.GONE);
            binding.cardContinuePractice.setVisibility(View.GONE);
            return;
        }
        binding.tvPracticeHeader.setVisibility(View.VISIBLE);
        binding.cardContinuePractice.setVisibility(View.VISIBLE);

        ExamHistoryEntry last = recent.get(0);
        binding.tvPracticeTitle.setText(last.getExamTitle());
        int pct = last.getTotalQuestions() > 0
                ? (int) (last.getCorrectCount() * 100.0 / last.getTotalQuestions())
                : 0;
        binding.progressPractice.setProgress(pct);
        binding.tvPracticeProgress.setText(pct + "%");

        View.OnClickListener clickListener = v -> listener.onSelectExam(last.getExamId());
        binding.cardContinuePractice.setOnClickListener(clickListener);
        binding.btnContinuePractice.setOnClickListener(clickListener);
    }
}
