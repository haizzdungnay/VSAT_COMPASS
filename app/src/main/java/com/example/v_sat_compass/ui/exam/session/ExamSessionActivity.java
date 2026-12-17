package com.example.v_sat_compass.ui.exam.session;

import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.data.repository.ExamSessionRepository;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.data.repository.SessionContentRepository;
import com.example.v_sat_compass.databinding.ActivityExamSessionBinding;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.ProctoringMonitor;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.button.MaterialButton;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ExamSessionActivity extends AppCompatActivity
        implements ExamQuestionOptionRenderer.OptionInteractionListener,
        ExamSessionContentLoader.Host,
        ExamSessionSubmitter.Host {

    private ActivityExamSessionBinding binding;
    private ExamSessionRepository sessionRepository;
    private SessionContentRepository sessionContentRepository;
    private OfflineExamRepository offlineExamRepository;

    private final ExamSessionStateStore state = new ExamSessionStateStore();
    private final ShortAnswerSyncHelper shortAnswerSyncHelper = new ShortAnswerSyncHelper();
    private final boolean clientSideProcessing = ApiClient.isClientSideExamProcessingEnabled();
    private final boolean backendExamContent = ApiClient.USE_BACKEND_EXAM_CONTENT;

    private ExamQuestionOptionRenderer optionRenderer;
    private ExamAudioController audioController;
    private ExamTimerController timerController;
    private ExamProctoringController proctoringController;
    private ExamAnswerSyncController answerSyncController;
    private ExamSessionSubmitter submitter;
    private ExamSessionContentLoader contentLoader;

    private long examId;
    private String examTitle;
    private String examSubject;
    private int durationMinutes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityExamSessionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                confirmExit();
            }
        });

        sessionRepository = new ExamSessionRepository();
        sessionContentRepository = new SessionContentRepository();
        offlineExamRepository = OfflineExamRepository.getInstance();

        examId = getIntent().getLongExtra("exam_id", 0L);
        examTitle = getIntent().getStringExtra("exam_title");
        examSubject = getIntent().getStringExtra("exam_subject");
        durationMinutes = getIntent().getIntExtra("duration_minutes", 60);
        state.setTotalQuestions(getIntent().getIntExtra("total_questions", 0));

        String examMode = getIntent().getStringExtra("exam_mode");
        boolean isScheduledMock = "SCHEDULED_MOCK".equalsIgnoreCase(examMode)
                || (examTitle != null && examTitle.toUpperCase(Locale.ROOT).contains("SCHEDULED_MOCK"));

        initControllers(isScheduledMock);
        bindHeaderAndNavigation();

        if (savedInstanceState != null
                && state.restoreFromBundle(savedInstanceState, durationMinutes, shortAnswerSyncHelper)) {
            updateSyncStatus(state.hasRemoteSession());
            audioController.syncPlayCountsFromServer();
            loadQuestion(state.getCurrentIndex());
            startTimer(state.getRemainingTimeMillis() > 0L
                    ? state.getRemainingTimeMillis()
                    : durationMinutes * 60_000L);
        } else {
            contentLoader.startSession();
        }
    }

    private void initControllers(boolean isScheduledMock) {
        answerSyncController = new ExamAnswerSyncController(
                this, sessionRepository, state, shortAnswerSyncHelper,
                clientSideProcessing, backendExamContent, this::isActivityAlive);

        proctoringController = new ExamProctoringController(
                this, isScheduledMock, sessionRepository, new ExamProctoringController.Host() {
                    @Nullable @Override public Long getActiveRemoteSessionId() {
                        return state.hasRemoteSession() ? state.getSessionId() : null;
                    }
                    @Override public boolean isSubmissionBlocked() {
                        return submitter != null && submitter.isSubmissionBlocked();
                    }
                    @Override public void onAutoSubmitTriggered() { submitter.submitExam(); }
                });

        timerController = new ExamTimerController(
                binding.tvTimer, this::isActivityAlive, new ExamTimerController.Listener() {
                    @Override public void onTick(long ms) { state.setRemainingTimeMillis(ms); }
                    @Override public void onTimeExpired() {
                        state.setRemainingTimeMillis(0L);
                        Toast.makeText(ExamSessionActivity.this,
                                "Hết giờ! Bài thi đang được nộp.", Toast.LENGTH_SHORT).show();
                        submitter.submitExam();
                    }
                });

        audioController = new ExamAudioController(
                this, examId, sessionRepository, offlineExamRepository,
                binding.layoutAudioPlayer, binding.btnAudioPlayPause, binding.tvAudioRemainingPlays,
                new ExamAudioController.Host() {
                    @Override public boolean isAlive() { return isActivityAlive(); }
                    @Nullable @Override public Long getActiveRemoteSessionId() {
                        return (state.hasRemoteSession() && state.getSessionId() != null
                                && !state.isOfflineDownloadedSession()) ? state.getSessionId() : null;
                    }
                    @Nullable @Override public QuestionGroup getActiveQuestionGroup() {
                        ExamQuestionModel m = state.getCurrentModel();
                        return m != null ? m.getQuestionGroup() : null;
                    }
                });

        submitter = new ExamSessionSubmitter(
                this, examId, examTitle, examSubject, clientSideProcessing, backendExamContent,
                sessionRepository, state, answerSyncController, proctoringController, this);

        contentLoader = new ExamSessionContentLoader(
                this, examId, clientSideProcessing, backendExamContent,
                sessionRepository, sessionContentRepository, offlineExamRepository, state, this);
        optionRenderer = new ExamQuestionOptionRenderer(this, this);
    }

    private void bindHeaderAndNavigation() {
        binding.tvExamTitle.setText(examTitle != null ? examTitle : "Đề thi");
        updateSyncStatus(false);
        binding.btnBack.setOnClickListener(v -> confirmExit());
        binding.btnPrevious.setOnClickListener(v -> navigateQuestion(-1));
        binding.btnNext.setOnClickListener(v -> navigateQuestion(1));
        binding.btnGrid.setOnClickListener(v -> showQuestionGrid());
        binding.btnBookmarkContainer.setOnClickListener(v -> toggleBookmark());
    }

    private void loadQuestion(int index) {
        List<Long> questionIds = state.getQuestionIds();
        int total = state.getTotalQuestions();
        if (questionIds.isEmpty() || total <= 0) {
            onEmptyExam("Đề thi này hiện chưa có câu hỏi nào.");
            return;
        }
        if (index < 0 || index >= questionIds.size()) return;

        state.setCurrentIndex(index);
        Long questionId = questionIds.get(index);
        state.enterQuestion(questionId);

        binding.tvQuestionNumber.setText("Câu " + (index + 1) + "/" + total);
        binding.progressQuestion.setProgress((int) (((index + 1) * 100.0) / total));
        binding.btnPrevious.setEnabled(index > 0);
        binding.btnNext.setText(index == total - 1 ? "Nộp bài" : "Tiếp theo");

        contentLoader.loadQuestionAt(index, questionId);
    }

    private void displayQuestionModel(@Nullable ExamQuestionModel model, @NonNull String emptyMessage) {
        state.setCurrentModel(model);
        QuestionGroup group = model != null ? model.getQuestionGroup() : null;
        audioController.bind(group);
        ExamFormatUiHelper.bindPassageWidget(
                this, binding.cardPassage, binding.tvPassageTitle, binding.tvPassageText,
                binding.wvPassageMath, binding.ivPassageImage, group);
        if (model == null) {
            binding.tvQuestionText.setText(emptyMessage);
            binding.ivQuestionImage.setVisibility(View.GONE);
            ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
            updateBookmarkIcon();
            return;
        }
        String content = !UiUtils.isBlank(model.getContent())
                ? model.getContent()
                : "(Câu hỏi chưa có nội dung)";
        KaTeXHelper.renderOrText(
                binding.wvQuestionMath,
                binding.tvQuestionText,
                "Câu " + (state.getCurrentIndex() + 1) + ": " + content);
        AvatarLoader.loadMediaImage(this, binding.ivQuestionImage, model.getImageUrl());
        renderCurrentOptions();
        updateBookmarkIcon();
    }

    private void renderCurrentOptions() {
        optionRenderer.render(binding.llOptions, state.getCurrentModel(), state);
    }

    // --- ExamSessionContentLoader.Host & ExamSessionSubmitter.Host ---

    @Override public boolean isAlive() { return isActivityAlive(); }
    @Override public void onStopTimer() { timerController.stop(); }
    @Override public void onRestartTimer(long ms) { startTimer(ms); }
    @Override public void onSyncStatusChanged(boolean online) { updateSyncStatus(online); }
    @Override public void onRemoteSessionStarted() { audioController.syncPlayCountsFromServer(); }
    @Override public void onQuestionsReady(boolean startTimerAfterLoad) {
        loadQuestion(0);
        if (startTimerAfterLoad) startTimer();
    }
    @Override public void onLoadingPlaceholder(@StringRes int textResId) {
        binding.tvQuestionText.setText(textResId);
        ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
    }
    @Override public void onQuestionLoaded(@Nullable ExamQuestionModel model, @NonNull String emptyMsg) {
        displayQuestionModel(model, emptyMsg);
    }
    @Override public void onQuestionLoadError(@NonNull String message) { binding.tvQuestionText.setText(message); }
    @Override public void onEmptyExam(@NonNull String message) {
        timerController.stop();
        ExamSessionDialogs.showEmptyExamAndExit(this, message, this::finish);
    }
    @Override public void onFatalStartError(@NonNull String message, boolean longToast) {
        Toast.makeText(this, message, longToast ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
        finish();
    }

    // --- ExamQuestionOptionRenderer.OptionInteractionListener ---

    @Override
    public void onSingleChoiceSelected(long questionId, @Nullable Long optionId) {
        state.selectSingleChoice(questionId, optionId);
        renderCurrentOptions();
        answerSyncController.submitAnswer(questionId, optionId);
    }

    @Override
    public void onTrueFalseSelected(
            long questionId, @Nullable Long optionId, @NonNull String propKey, boolean value) {
        Map<String, Object> payload = state.selectTrueFalse(questionId, optionId, propKey, value);
        answerSyncController.submitAnswer(questionId, optionId, payload);
        renderCurrentOptions();
    }

    @Override
    public void onMatchingSelected(
            long questionId, @Nullable Long optionId, @NonNull String itemKey, @NonNull String choiceKey) {
        Map<String, Object> payload = state.selectMatching(questionId, optionId, itemKey, choiceKey);
        answerSyncController.submitAnswer(questionId, optionId, payload);
        renderCurrentOptions();
    }

    @Override
    public void onShortAnswerTextChanged(long questionId, @NonNull String rawText) {
        answerSyncController.onShortAnswerTextChanged(questionId, rawText);
        answerSyncController.scheduleDebouncedShortAnswerSync(questionId);
    }

    @Override
    public void onShortAnswerSaveClicked(
            long questionId, @NonNull String rawText, @NonNull MaterialButton saveButton) {
        answerSyncController.cancelPendingDebounce();
        String textVal = answerSyncController.onShortAnswerTextChanged(questionId, rawText);
        answerSyncController.flushDirtyShortAnswer(questionId, null);
        if (!textVal.isEmpty()) {
            saveButton.setText("Cập nhật đáp án");
            Toast.makeText(this, "Đã lưu đáp án: " + textVal, Toast.LENGTH_SHORT).show();
        } else {
            saveButton.setText("Lưu đáp án");
            Toast.makeText(this, "Đã xóa đáp án", Toast.LENGTH_SHORT).show();
        }
    }

    private void navigateQuestion(int direction) {
        answerSyncController.flushAllDirtyShortAnswers();
        int newIndex = state.getCurrentIndex() + direction;
        if (newIndex >= 0 && newIndex < state.getTotalQuestions()) {
            loadQuestion(newIndex);
        } else if (newIndex >= state.getTotalQuestions()) {
            confirmSubmit();
        }
    }

    private void confirmSubmit() {
        answerSyncController.flushAllDirtyShortAnswers();
        ExamSessionDialogs.showSubmitConfirmation(this, state, submitter::submitExam);
    }

    private void showQuestionGrid() {
        if (state.getQuestionIds().isEmpty() || state.getTotalQuestions() <= 0) {
            onEmptyExam("Đề thi này hiện chưa có câu hỏi nào.");
            return;
        }
        ExamSessionDialogs.showQuestionGrid(
                this, state,
                position -> {
                    answerSyncController.flushAllDirtyShortAnswers();
                    loadQuestion(position);
                },
                this::confirmSubmit);
    }

    private void confirmExit() {
        ExamSessionDialogs.showExitConfirmation(this, submitter::submitExam, () -> {
            proctoringController.stopLockTask();
            finish();
        });
    }

    private void toggleBookmark() {
        Long qId = state.getCurrentQuestionId();
        if (qId == null) return;
        state.toggleBookmark(qId);
        updateBookmarkIcon();
    }

    private void updateBookmarkIcon() {
        boolean bookmarked = state.isBookmarked(state.getCurrentQuestionId());
        binding.btnBookmark.setColorFilter(ContextCompat.getColor(
                this, bookmarked ? R.color.warning : R.color.text_secondary));
    }

    private void updateSyncStatus(boolean onlineSyncEnabled) {
        if (onlineSyncEnabled) {
            String variant = state.getVariantCode();
            String statusText = !UiUtils.isBlank(variant)
                    ? getString(R.string.sync_status_online_variant, variant.trim())
                    : getString(R.string.sync_status_online);
            binding.tvSyncStatus.setText(statusText);
            binding.tvSyncStatus.setTextColor(ContextCompat.getColor(this, R.color.primary));
        } else {
            binding.tvSyncStatus.setText(R.string.sync_status_offline);
            binding.tvSyncStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void startTimer() {
        long initialMillis = state.getRemainingTimeMillis() > 0L
                ? state.getRemainingTimeMillis()
                : durationMinutes * 60_000L;
        startTimer(initialMillis);
    }

    private void startTimer(long millis) {
        state.setRemainingTimeMillis(Math.max(0L, millis));
        timerController.start(millis);
    }

    private boolean isActivityAlive() {
        return binding != null && !isFinishing() && !isDestroyed();
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        answerSyncController.flushAllDirtyShortAnswers();
        state.recordCurrentQuestionTime();
        state.saveToBundle(outState);
    }

    @Override protected void onResume() {
        super.onResume();
        state.resumeActiveQuestionTimer();
        proctoringController.startLockTaskIfNeeded(submitter.isSessionSubmitted());
    }

    @Override protected void onPause() {
        super.onPause();
        answerSyncController.flushAllDirtyShortAnswers();
        state.pauseActiveQuestionTimer();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (proctoringController != null) proctoringController.onWindowFocusChanged(hasFocus);
    }

    @Override public void onMultiWindowModeChanged(boolean isInMultiWindowMode, Configuration newConfig) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig);
        if (proctoringController != null) proctoringController.onMultiWindowModeChanged(isInMultiWindowMode);
    }

    @Override protected void onStop() {
        super.onStop();
        if (proctoringController != null) proctoringController.onStop();
    }

    public ProctoringMonitor getProctoringMonitor() {
        return proctoringController != null ? proctoringController.getMonitor() : null;
    }

    public boolean isProctoringActive() {
        return proctoringController != null && proctoringController.isProctoringActive();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (answerSyncController != null) answerSyncController.cancelPendingDebounce();
        if (proctoringController != null) proctoringController.stopLockTask();
        if (timerController != null) timerController.stop();
        if (audioController != null) audioController.release();
        if (binding != null) {
            ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
            KaTeXHelper.destroyWebView(binding.wvPassageMath);
            KaTeXHelper.destroyWebView(binding.wvQuestionMath);
            binding = null;
        }
        if (offlineExamRepository != null) offlineExamRepository.clearDecryptedAudioCache(this, examId);
    }
}
