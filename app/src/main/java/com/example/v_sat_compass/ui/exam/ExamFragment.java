package com.example.v_sat_compass.ui.exam;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.repository.ExamRepository;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.data.repository.OfflineExamSyncRepository;
import com.example.v_sat_compass.sync.OfflineExamSyncWorker;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.databinding.FragmentExamBinding;
import com.example.v_sat_compass.ui.exam.adapter.ExamAdapter;

import java.util.ArrayList;
import java.util.List;

public class ExamFragment extends Fragment {

    private FragmentExamBinding binding;
    private ExamAdapter adapter;
    private List<Exam> allExams = new ArrayList<>();
    private String selectedSubject = null; // null = all
    private String searchQuery = "";
    private final boolean clientSideProcessing = ApiClient.isClientSideExamProcessingEnabled();
    private final boolean backendExamContent = ApiClient.USE_BACKEND_EXAM_CONTENT;
    private final OfflineExamRepository offlineExamRepository = OfflineExamRepository.getInstance();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentExamBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        adapter = new ExamAdapter();
        binding.rvExams.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvExams.setAdapter(adapter);

        adapter.setOnExamClickListener(exam -> navigateToDetail(exam));
        adapter.setOnExamDownloadClickListener(this::downloadExam);

        setupChipFilters();
        setupSearch();

        binding.btnDownloadedExams.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), DownloadedExamsActivity.class)));
        binding.swipeRefresh.setOnRefreshListener(this::loadExams);
        OfflineExamSyncRepository.getInstance().syncPending(requireContext());
        OfflineExamSyncWorker.scheduleSync(requireContext());
        loadExams();
    }

    private void setupChipFilters() {
        binding.chipAll.setOnClickListener(v -> selectChip(null));
        binding.chipMath.setOnClickListener(v -> selectChip("Toán"));
        binding.chipEnglish.setOnClickListener(v -> selectChip("Tiếng Anh"));
        binding.chipPhysics.setOnClickListener(v -> selectChip("Vật lí"));
        binding.chipChemistry.setOnClickListener(v -> selectChip("Hóa học"));
        binding.chipBiology.setOnClickListener(v -> selectChip("Sinh học"));
        binding.chipHistory.setOnClickListener(v -> selectChip("Lịch sử"));
        binding.chipGeography.setOnClickListener(v -> selectChip("Địa lí"));
        binding.chipLiterature.setOnClickListener(v -> selectChip("Ngữ văn"));
    }

    private void selectChip(String subject) {
        selectedSubject = subject;

        updateChipStyle(binding.chipAll, subject == null);
        updateChipStyle(binding.chipMath, "Toán".equals(subject));
        updateChipStyle(binding.chipEnglish, "Tiếng Anh".equals(subject));
        updateChipStyle(binding.chipPhysics, "Vật lí".equals(subject));
        updateChipStyle(binding.chipChemistry, "Hóa học".equals(subject));
        updateChipStyle(binding.chipBiology, "Sinh học".equals(subject));
        updateChipStyle(binding.chipHistory, "Lịch sử".equals(subject));
        updateChipStyle(binding.chipGeography, "Địa lí".equals(subject));
        updateChipStyle(binding.chipLiterature, "Ngữ văn".equals(subject));

        applyFilters();
    }

    private void updateChipStyle(TextView chip, boolean selected) {
        if (selected) {
            chip.setBackgroundResource(R.drawable.bg_chip_selected);
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
        } else {
            chip.setBackgroundResource(R.drawable.bg_chip_unselected);
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        }
    }

    private void setupSearch() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().trim().toLowerCase();
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private boolean matchesSubject(String examSubject, String filter) {
        if (filter == null) return true;
        if (examSubject == null) return false;
        String normExam = examSubject.toLowerCase(java.util.Locale.ROOT)
                .replace("lý", "lí")
                .replace("hoá", "hóa");
        String normFilter = filter.toLowerCase(java.util.Locale.ROOT)
                .replace("lý", "lí")
                .replace("hoá", "hóa");
        return normExam.contains(normFilter);
    }

    private void applyFilters() {
        List<Exam> filtered = new ArrayList<>();
        for (Exam exam : allExams) {
            if (exam == null || exam.getTotalQuestions() <= 0) continue;
            boolean subjectMatch = matchesSubject(exam.getSubjectName(), selectedSubject);

            // Search filter
            boolean searchMatch = searchQuery.isEmpty() ||
                    (exam.getTitle() != null && exam.getTitle().toLowerCase().contains(searchQuery)) ||
                    (exam.getSubjectName() != null && exam.getSubjectName().toLowerCase().contains(searchQuery));

            if (subjectMatch && searchMatch) {
                filtered.add(exam);
            }
        }

        adapter.setExams(filtered);
        refreshDownloadedStates();

        if (filtered.isEmpty()) {
            binding.tvEmpty.setVisibility(View.VISIBLE);
            binding.tvEmpty.setText(searchQuery.isEmpty() ? "Không có đề thi nào" : "Không tìm thấy kết quả");
        } else {
            binding.tvEmpty.setVisibility(View.GONE);
        }
    }

    private void loadExams() {
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.tvEmpty.setVisibility(View.GONE);

        if (!backendExamContent && clientSideProcessing) {
            binding.progressBar.setVisibility(View.GONE);
            binding.swipeRefresh.setRefreshing(false);
            allExams = ExamRepository.getInstance().getLocalPublishedExams(requireContext());
            applyFilters();
            return;
        }

        if (getContext() != null && !NetworkUtils.isOnline(requireContext())) {
            binding.progressBar.setVisibility(View.GONE);
            binding.swipeRefresh.setRefreshing(false);
            loadOfflineFallback(null);
            return;
        }

        ExamRepository.getInstance().loadPublishedExams(null, new ExamRepository.ExamsCallback() {
            @Override
            public void onSuccess(List<Exam> exams) {
                if (binding == null) return;
                binding.progressBar.setVisibility(View.GONE);
                binding.swipeRefresh.setRefreshing(false);
                allExams = exams != null ? exams : new ArrayList<>();
                applyFilters();
            }

            @Override
            public void onError(String message) {
                if (binding == null) return;
                binding.progressBar.setVisibility(View.GONE);
                binding.swipeRefresh.setRefreshing(false);
                loadOfflineFallback(message);
            }
        });
    }

    private void loadOfflineFallback(String message) {
        if (getContext() == null || binding == null) return;
        allExams = ExamRepository.getInstance().getLocalPublishedExams(requireContext());
        applyFilters();
        Toast.makeText(requireContext(),
                message != null ? message : getString(R.string.exam_offline_fallback),
                Toast.LENGTH_SHORT).show();
    }

    private void navigateToDetail(Exam exam) {
        Intent intent = new Intent(requireContext(), ExamDetailActivity.class);
        intent.putExtra("exam_id", exam.getId());
        intent.putExtra("exam_title", exam.getTitle());
        intent.putExtra("exam_description", exam.getDescription());
        intent.putExtra("exam_subject", exam.getSubjectName());
        intent.putExtra("exam_difficulty", exam.getDifficulty());
        intent.putExtra("total_questions", exam.getTotalQuestions());
        intent.putExtra("duration_minutes", exam.getDurationMinutes());
        intent.putExtra("exam_pricing_type", exam.getPricingType());
        if (exam.getPrice() != null) {
            intent.putExtra("exam_price", exam.getPrice());
        }
        if (exam.getHasAccess() != null) {
            intent.putExtra("exam_has_access", exam.getHasAccess());
        }
        if (exam.getExamMode() != null) {
            intent.putExtra("exam_mode", exam.getExamMode());
        }
        startActivity(intent);
    }

    private void downloadExam(Exam exam) {
        if (exam == null || exam.getId() == null || !exam.isAccessible()) {
            return;
        }
        long examId = exam.getId();
        adapter.setDownloading(examId, true);
        offlineExamRepository.downloadExam(requireContext(), examId, new OfflineExamRepository.DownloadCallback() {
            @Override
            public void onSuccess(com.example.v_sat_compass.data.model.OfflineExamBundle bundle) {
                if (binding == null) return;
                adapter.setDownloading(examId, false);
                refreshDownloadedStates();
                Toast.makeText(requireContext(), R.string.exam_downloaded_success, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                if (binding == null) return;
                adapter.setDownloading(examId, false);
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void refreshDownloadedStates() {
        if (getContext() == null) return;
        List<Long> idsToCheck = new ArrayList<>();
        for (Exam exam : allExams) {
            if (exam.getId() != null) {
                idsToCheck.add(exam.getId());
            }
        }
        offlineExamRepository.findDownloadedExamIds(requireContext(), idsToCheck, ids -> {
            if (binding == null) return;
            adapter.setDownloadedExamIds(new java.util.HashSet<>(ids));
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
