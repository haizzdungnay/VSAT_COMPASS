package com.example.v_sat_compass.ui.practice;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.v_sat_compass.BuildConfig;
import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.local.LocalExamDataSource;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.ExamHistoryEntry;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.TopicStatsResponse;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.data.repository.StudentStatsRepository;
import com.example.v_sat_compass.databinding.FragmentPracticeBinding;
import com.example.v_sat_compass.ui.exam.session.BackendReviewSnapshotStore;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.OfflineDemoDataHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PracticeFragment extends Fragment {

    public interface LabelProvider {
        String labelFor(int percentage);
    }

    private FragmentPracticeBinding binding;
    private PracticeTopicAdapter adapter;
    private final StudentStatsRepository statsRepository = new StudentStatsRepository();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPracticeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        adapter = new PracticeTopicAdapter();
        adapter.setLabelProvider(this::proficiencyLabel);
        adapter.setListener(this::openPracticeForTopic);
        binding.rvPracticeTopics.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvPracticeTopics.setAdapter(adapter);
    }

    @Override
    public void onResume() {
        super.onResume();
        loadPracticeData();
    }

    private void loadPracticeData() {
        if (getContext() == null || !isAdded()) {
            return;
        }
        if (!NetworkUtils.isOnline(requireContext())) {
            loadOfflinePracticeData();
            return;
        }
        statsRepository.loadWeakTopicStats(new StudentStatsRepository.TopicStatsCallback() {
            @Override
            public void onSuccess(List<TopicStatsResponse> topics) {
                if (binding == null || !isAdded()) {
                    return;
                }
                if (topics == null || topics.isEmpty()) {
                    loadLocalTopicStats(null);
                } else {
                    renderTopics(topics);
                }
            }

            @Override
            public void onError(String message) {
                if (binding == null || !isAdded()) {
                    return;
                }
                loadLocalTopicStats(null);
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadOfflinePracticeData() {
        if (binding == null || !isAdded() || getContext() == null) {
            return;
        }
        loadLocalTopicStats(() -> {
            if (binding == null || !isAdded()) {
                return;
            }
            Toast.makeText(requireContext(), R.string.offline_demo_mode, Toast.LENGTH_SHORT).show();
        });
    }

    private void loadLocalTopicStats(@Nullable Runnable afterRender) {
        if (getContext() == null || !isAdded()) {
            return;
        }
        ExamHistoryRepository.getInstance().getAll(requireContext(), historyList -> {
            if (binding == null || !isAdded()) {
                return;
            }
            Map<String, int[]> aggregates = new LinkedHashMap<>();
            for (ExamHistoryEntry entry : historyList) {
                Exam examDetail = LocalExamDataSource.getInstance()
                        .getExamDetail(requireContext(), entry.getExamId());
                if (examDetail == null || examDetail.getQuestions() == null) {
                    continue;
                }
                Map<Long, Long> selectedAnswers =
                        BackendReviewSnapshotStore.parseSelectedAnswersJson(entry.getSelectedAnswersJson());
                for (Exam.ExamQuestion eq : examDetail.getQuestions()) {
                    Question q = LocalExamDataSource.getInstance()
                            .getQuestion(requireContext(), eq.getQuestionId());
                    if (q == null) {
                        continue;
                    }
                    String topicName = q.getTopicName() != null ? q.getTopicName() : "Khác";
                    int[] counts = aggregates.computeIfAbsent(topicName, k -> new int[]{0, 0});
                    counts[1]++;
                    if (selectedAnswers.containsKey(q.getId())) {
                        counts[0]++;
                    }
                }
            }
            List<TopicStatsResponse> result = new ArrayList<>();
            for (Map.Entry<String, int[]> entry : aggregates.entrySet()) {
                int correct = entry.getValue()[0];
                int total = entry.getValue()[1];
                TopicStatsResponse row = new TopicStatsResponse();
                row.setTopicName(entry.getKey());
                row.setCorrect(correct);
                row.setTotal(total);
                row.setPercentage(total > 0 ? (int) Math.round(correct * 100.0 / total) : 0);
                result.add(row);
            }
            if (result.isEmpty() && !NetworkUtils.isOnline(requireContext()) && BuildConfig.DEBUG) {
                renderTopics(OfflineDemoDataHelper.getDemoTopicStats());
            } else {
                renderTopics(result);
            }
            if (afterRender != null) {
                afterRender.run();
            }
        });
    }

    private void renderTopics(@NonNull List<TopicStatsResponse> topics) {
        if (binding == null || !isAdded()) {
            return;
        }
        if (topics.isEmpty()) {
            binding.tvPracticeEmpty.setVisibility(View.VISIBLE);
            binding.rvPracticeTopics.setVisibility(View.GONE);
        } else {
            binding.tvPracticeEmpty.setVisibility(View.GONE);
            binding.rvPracticeTopics.setVisibility(View.VISIBLE);
            adapter.setItems(topics);
        }
    }

    private void openPracticeForTopic(@NonNull TopicStatsResponse topic) {
        if (getContext() == null || !isAdded()) {
            return;
        }
        if (!NetworkUtils.isOnline(requireContext())) {
            Toast.makeText(requireContext(), "Cần có mạng để luyện thông minh", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(requireContext(), PracticeSessionActivity.class);
        if (topic.getTopicId() != null) {
            intent.putExtra(PracticeSessionActivity.EXTRA_TOPIC_ID, topic.getTopicId());
        }
        intent.putExtra(PracticeSessionActivity.EXTRA_TOPIC_NAME,
                topic.getTopicName() != null ? topic.getTopicName() : "Luyện thông minh");
        startActivity(intent);
    }

    private String proficiencyLabel(int pct) {
        if (pct == 0) {
            return getString(R.string.practice_proficiency_start);
        } else if (pct < 50) {
            return getString(R.string.practice_proficiency_low, pct);
        } else if (pct < 80) {
            return getString(R.string.practice_proficiency_mid, pct);
        }
        return getString(R.string.practice_proficiency_high, pct);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
