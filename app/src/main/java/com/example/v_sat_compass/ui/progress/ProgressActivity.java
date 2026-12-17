package com.example.v_sat_compass.ui.progress;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.ExamHistoryEntry;
import com.example.v_sat_compass.data.model.ScoreConstants;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.databinding.ActivityProgressBinding;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ProgressActivity extends AppCompatActivity {
    private ActivityProgressBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProgressBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());
        binding.tvBack.setOnClickListener(v -> finish());
        loadProgress();
    }

    private void loadProgress() {
        ExamHistoryRepository.getInstance().getAll(this, entries -> {
            if (isFinishing() || isDestroyed() || binding == null) return;
            List<ExamHistoryEntry> sorted = new ArrayList<>(entries);
            Collections.sort(sorted, (a, b) -> Long.compare(a.getSubmittedAtMillis(), b.getSubmittedAtMillis()));
            render(sorted);
        });
    }

    private void render(List<ExamHistoryEntry> entries) {
        boolean enoughData = hasEnoughData(entries);
        binding.contentProgress.setVisibility(enoughData ? View.VISIBLE : View.GONE);
        binding.contentEmpty.setVisibility(enoughData ? View.GONE : View.VISIBLE);
        if (!enoughData) return;

        Map<String, SubjectAggregate> bySubject = aggregateBySubject(entries);
        binding.chartTrend.setScores(extractScores(entries));
        binding.tvAttempts.setText(String.valueOf(entries.size()));
        binding.tvAvgTime.setText(calculateAvgTimePerQuestion(entries));
        renderSubjects(bySubject);
    }

    static boolean hasEnoughData(List<ExamHistoryEntry> entries) {
        return entries != null && entries.size() >= 2;
    }

    static Map<String, SubjectAggregate> aggregateBySubject(List<ExamHistoryEntry> entries) {
        Map<String, SubjectAggregate> bySubject = new LinkedHashMap<>();
        if (entries == null) return bySubject;
        for (ExamHistoryEntry entry : entries) {
            String subject = normalizeSubject(entry.getSubject());
            SubjectAggregate aggregate = bySubject.computeIfAbsent(subject, k -> new SubjectAggregate());
            aggregate.add(entry);
        }
        return bySubject;
    }

    static List<Integer> extractScores(List<ExamHistoryEntry> entries) {
        List<Integer> scores = new ArrayList<>();
        if (entries == null) return scores;
        for (ExamHistoryEntry entry : entries) {
            scores.add(entry.getScore());
        }
        return scores;
    }

    static String calculateAvgTimePerQuestion(List<ExamHistoryEntry> entries) {
        if (entries == null || entries.isEmpty()) return "--";
        long totalSeconds = 0L;
        int totalQuestions = 0;
        for (ExamHistoryEntry entry : entries) {
            totalSeconds += Math.max(0L, entry.getTimeSpentSeconds());
            totalQuestions += Math.max(0, entry.getTotalQuestions());
        }
        return totalQuestions > 0 ? String.valueOf(Math.round(totalSeconds * 1.0 / totalQuestions)) : "--";
    }

    private void renderSubjects(Map<String, SubjectAggregate> bySubject) {
        binding.subjectBreakdown.removeAllViews();
        for (Map.Entry<String, SubjectAggregate> entry : bySubject.entrySet()) {
            SubjectAggregate aggregate = entry.getValue();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, UiUtils.dpToPx(this, 10), 0, UiUtils.dpToPx(this, 6));
            binding.subjectBreakdown.addView(row);

            TextView title = new TextView(this);
            title.setText(entry.getKey() + "  " + aggregate.averageScore() + "/"
                    + ScoreConstants.VSAT_MAX_SCORE + "  " + aggregate.averageAccuracy() + "%");
            title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            title.setTextSize(14);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(title);

            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(ScoreConstants.VSAT_MAX_SCORE);
            bar.setProgress(Math.min(ScoreConstants.VSAT_MAX_SCORE, aggregate.averageScore()));
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, UiUtils.dpToPx(this, 8));
            barLp.topMargin = UiUtils.dpToPx(this, 6);
            bar.setLayoutParams(barLp);
            row.addView(bar);

            TextView detail = new TextView(this);
            detail.setText(aggregate.count + " lượt thi, " + aggregate.averageSecondsPerQuestion() + " giây/câu");
            detail.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            detail.setTextSize(12);
            row.addView(detail);
        }
    }

    static String normalizeSubject(String subject) {
        if (subject == null || subject.trim().isEmpty()) return "General";
        return subject.trim();
    }

    static class SubjectAggregate {
        int count;
        int scoreSum;
        int correctSum;
        int questionSum;
        long secondsSum;

        void add(ExamHistoryEntry entry) {
            count += 1;
            scoreSum += entry.getScore();
            correctSum += Math.max(0, entry.getCorrectCount());
            questionSum += Math.max(0, entry.getTotalQuestions());
            secondsSum += Math.max(0L, entry.getTimeSpentSeconds());
        }

        int averageScore() {
            return count > 0 ? Math.round(scoreSum * 1f / count) : 0;
        }

        int averageAccuracy() {
            return questionSum > 0 ? Math.round(correctSum * 100f / questionSum) : 0;
        }

        int averageSecondsPerQuestion() {
            return questionSum > 0 ? Math.round(secondsSum * 1f / questionSum) : 0;
        }
    }
}
