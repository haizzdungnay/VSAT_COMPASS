package com.example.v_sat_compass.ui.home;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.GamificationState;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.data.repository.AuthRepository;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.data.repository.ExamRepository;
import com.example.v_sat_compass.data.repository.FlashcardRepository;
import com.example.v_sat_compass.data.repository.GamificationRepository;
import com.example.v_sat_compass.databinding.FragmentHomeBinding;
import com.example.v_sat_compass.ui.common.GamificationCardBinder;
import com.example.v_sat_compass.ui.exam.ExamDetailActivity;
import com.example.v_sat_compass.ui.history.ExamHistoryActivity;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.AvatarPreferences;
import com.example.v_sat_compass.util.GreetingFormatter;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.UiUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HomeFragment extends Fragment {

    private static final String TAG = "HomeFragment";

    private FragmentHomeBinding binding;
    private final AuthRepository authRepository = new AuthRepository();
    private final boolean clientSideProcessing = ApiClient.isClientSideExamProcessingEnabled();
    private final boolean backendExamContent = ApiClient.USE_BACKEND_EXAM_CONTENT;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService avatarExecutor;
    private GamificationCardBinder gamificationCardBinder;
    private HomeShortcutCardsBinder shortcutCardsBinder;
    private String localAvatarUri = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        avatarExecutor = Executors.newSingleThreadExecutor();
        binding.rvSuggestions.setLayoutManager(
                new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvUpcomingExams.setLayoutManager(
                new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));

        LinearLayout root = (LinearLayout) binding.getRoot().getChildAt(0);
        gamificationCardBinder = GamificationCardBinder.attachHomeCard(requireContext(), root, 1);
        shortcutCardsBinder = HomeShortcutCardsBinder.attach(requireContext(), root, 2);

        binding.tvViewAllHistory.setOnClickListener(v -> {
            if (isViewActive()) {
                startActivity(new Intent(requireContext(), ExamHistoryActivity.class));
            }
        });

        loadLocalAvatar();
        loadUserProfile();
        loadExams();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadHistoryStats();
        loadGamification();
        loadFlashcardDueCount();
    }

    private boolean isViewActive() {
        return binding != null && isAdded() && getContext() != null;
    }

    private void loadGamification() {
        if (!isViewActive()) return;
        GamificationRepository.getInstance().getState(requireContext(), this::renderGamification);
    }

    private void renderGamification(@Nullable GamificationState state) {
        if (!isViewActive() || gamificationCardBinder == null || state == null) return;
        gamificationCardBinder.bind(requireContext(), state);
    }

    private void loadFlashcardDueCount() {
        if (!isViewActive()) return;
        FlashcardRepository.getInstance().getDueCards(requireContext(), cards -> {
            if (!isViewActive() || shortcutCardsBinder == null) return;
            shortcutCardsBinder.updateFlashcardDueCount(requireContext(), cards != null ? cards.size() : 0);
        });
    }

    private void loadUserProfile() {
        if (!isViewActive()) return;
        String defaultName = getString(R.string.home_greeting_default_name);
        binding.tvGreeting.setText(GreetingFormatter.buildCurrentGreeting(null, defaultName));

        authRepository.getMe(new AuthRepository.AuthCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile user) {
                if (!isViewActive() || user == null) return;
                binding.tvGreeting.setText(GreetingFormatter.buildCurrentGreeting(
                        user.getFullName(), getString(R.string.home_greeting_default_name)));
                if (!UiUtils.isBlank(user.getAvatarUrl()) && localAvatarUri.isEmpty()) {
                    applyAvatarUri(user.getAvatarUrl());
                }
            }

            @Override
            public void onError(String message) {
                Log.d(TAG, "loadUserProfile() API failed, using default greeting");
            }
        });
    }

    private void loadHistoryStats() {
        if (!isViewActive()) return;
        ExamHistoryRepository.getInstance().getStats(requireContext(), stats -> {
            if (!isViewActive() || stats == null) return;
            HomeStatsBinder.bindStats(requireContext(), binding, stats);
            ExamHistoryRepository.getInstance().getRecent(requireContext(), 1, recent -> {
                if (!isViewActive()) return;
                HomeStatsBinder.bindRecentContinueCard(binding, recent, this::openExamById);
            });
        });
    }

    private void loadExams() {
        if (!isViewActive()) return;
        if (!backendExamContent && clientSideProcessing) {
            renderExams(ExamRepository.getInstance().getLocalPublishedExams(requireContext()));
            return;
        }
        if (!NetworkUtils.isOnline(requireContext())) {
            Toast.makeText(requireContext(), R.string.exam_offline_fallback, Toast.LENGTH_SHORT).show();
            renderExams(ExamRepository.getInstance().getLocalPublishedExams(requireContext()));
            return;
        }
        ExamRepository.getInstance().loadPublishedExams(null, new ExamRepository.ExamsCallback() {
            @Override
            public void onSuccess(List<Exam> exams) {
                if (isViewActive()) renderExams(exams);
            }

            @Override
            public void onError(String message) {
                if (!isViewActive()) return;
                Toast.makeText(requireContext(),
                        UiUtils.nonEmpty(message, getString(R.string.exam_offline_fallback)),
                        Toast.LENGTH_SHORT).show();
                renderExams(ExamRepository.getInstance().getLocalPublishedExams(requireContext()));
            }
        });
    }

    private void openExamById(long examId) {
        if (!isViewActive()) return;
        if (!backendExamContent || !NetworkUtils.isOnline(requireContext())) {
            Exam exam = ExamRepository.getInstance().getLocalExamDetail(requireContext(), examId);
            if (exam != null) navigateToExamDetail(exam);
            return;
        }
        ExamRepository.getInstance().loadExamDetail(examId, new ExamRepository.ExamCallback() {
            @Override
            public void onSuccess(Exam exam) {
                if (isViewActive() && exam != null) navigateToExamDetail(exam);
            }

            @Override
            public void onError(String message) {
                if (!isViewActive()) return;
                Exam exam = ExamRepository.getInstance().getLocalExamDetail(requireContext(), examId);
                if (exam != null) {
                    navigateToExamDetail(exam);
                } else {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void renderExams(@Nullable List<Exam> exams) {
        if (!isViewActive() || exams == null || exams.isEmpty()) return;
        List<Exam> displayable = new ArrayList<>();
        for (Exam exam : exams) {
            if (exam != null && exam.getTotalQuestions() > 0) displayable.add(exam);
        }
        if (displayable.isEmpty()) displayable = exams;

        binding.rvUpcomingExams.setAdapter(new UpcomingExamAdapter(
                displayable.subList(0, Math.min(5, displayable.size())), this::navigateToExamDetail));
        binding.rvSuggestions.setAdapter(new SuggestionAdapter(
                displayable.subList(0, Math.min(4, displayable.size())), this::navigateToExamDetail));
    }

    private void loadLocalAvatar() {
        if (!isViewActive() || avatarExecutor == null || avatarExecutor.isShutdown()) return;
        Context appContext = requireContext().getApplicationContext();
        avatarExecutor.execute(() -> {
            String avatarUri = AvatarPreferences.getCurrentUserAvatar(appContext);
            mainHandler.post(() -> {
                if (!isViewActive()) return;
                localAvatarUri = avatarUri != null ? avatarUri : "";
                if (!localAvatarUri.isEmpty()) applyAvatarUri(localAvatarUri);
            });
        });
    }

    private void applyAvatarUri(@Nullable String avatarUri) {
        if (!isViewActive() || UiUtils.isBlank(avatarUri)) return;
        AvatarLoader.load(requireContext(), binding.ivAvatar, avatarUri);
    }

    private void navigateToExamDetail(@NonNull Exam exam) {
        if (!isViewActive()) return;
        startActivity(ExamDetailActivity.createIntent(requireContext(), exam));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        if (avatarExecutor != null) {
            avatarExecutor.shutdownNow();
            avatarExecutor = null;
        }
        gamificationCardBinder = null;
        shortcutCardsBinder = null;
        binding = null;
    }
}
