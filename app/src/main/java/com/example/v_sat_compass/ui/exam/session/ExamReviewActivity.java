package com.example.v_sat_compass.ui.exam.session;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.local.LocalExamDataSource;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.data.model.session.QuestionAnswerKeyResponse;
import com.example.v_sat_compass.data.model.session.SessionAnswerKeysResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.data.repository.AiExplanationRepository;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.data.repository.SessionContentRepository;
import com.example.v_sat_compass.data.repository.TicketRepository;
import com.example.v_sat_compass.databinding.ActivityExamReviewBinding;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class ExamReviewActivity extends AppCompatActivity
        implements ExamReviewActionsController.Host {

    private static final String TAG = "ExamReviewActivity";
    private static final String KEY_CURRENT_INDEX = "review_current_index";

    public static final String EXTRA_EXAM_ID = "review_exam_id";
    public static final String EXTRA_SELECTED_ANSWERS_JSON = "review_selected_answers_json";
    public static final String EXTRA_ANSWER_PAYLOADS_JSON = "review_answer_payloads_json";

    private ActivityExamReviewBinding binding;
    private SessionContentRepository sessionContentRepository;
    private OfflineExamRepository offlineExamRepository;
    private ExamReviewOptionRenderer optionRenderer;
    private ReviewAudioController audioController;
    private ExamReviewActionsController actionsController;

    private long examId;
    private Map<Long, Long> selectedAnswers = new HashMap<>();
    private Map<Long, Map<String, Object>> answerPayloads = new HashMap<>();
    private final List<Long> questionIds = new ArrayList<>();
    private final Map<Long, SessionQuestionContentResponse> backendQuestionById = new HashMap<>();
    private final Map<Long, QuestionAnswerKeyResponse> backendAnswerKeyByQuestionId = new HashMap<>();

    private int currentIndex;
    private long backendSessionId;
    private boolean backendReviewMode;
    private boolean answersLockedByPolicy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityExamReviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        examId = getIntent().getLongExtra(EXTRA_EXAM_ID, 0L);
        if (examId == 0L) {
            Log.e(TAG, "onCreate() called with invalid examId=0");
            Toast.makeText(this, getString(R.string.review_question_load_error), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        selectedAnswers = BackendReviewSnapshotStore.parseSelectedAnswersJson(
                getIntent().getStringExtra(EXTRA_SELECTED_ANSWERS_JSON));
        answerPayloads = BackendReviewSnapshotStore.parseAnswerPayloadsJson(
                this, examId, getIntent().getStringExtra(EXTRA_ANSWER_PAYLOADS_JSON));

        sessionContentRepository = new SessionContentRepository();
        offlineExamRepository = OfflineExamRepository.getInstance();
        optionRenderer = new ExamReviewOptionRenderer(this);
        audioController = new ReviewAudioController(
                this, examId, offlineExamRepository,
                binding.layoutReviewAudio, binding.btnReviewAudioPlayPause,
                binding.tvReviewAudioStatus, this::isActivityAlive);
        actionsController = new ExamReviewActionsController(
                this, binding, new AiExplanationRepository(), new TicketRepository(),
                this::isActivityAlive, this);

        backendReviewMode = ApiClient.USE_BACKEND_EXAM_CONTENT && loadBackendReviewSnapshot();
        if (!backendReviewMode) loadQuestionsFromLocal();
        if (questionIds.isEmpty()) {
            Log.w(TAG, "onCreate() no questions loaded for examId=" + examId);
            Toast.makeText(this, getString(R.string.review_question_load_error), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (savedInstanceState != null) {
            currentIndex = savedInstanceState.getInt(KEY_CURRENT_INDEX, 0);
            if (currentIndex < 0 || currentIndex >= questionIds.size()) currentIndex = 0;
        }

        bindClickListeners();
        if (backendReviewMode) loadBackendAnswerKeys(); else showQuestion(currentIndex);
    }

    private void bindClickListeners() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnPrevious.setOnClickListener(v -> navigate(-1));
        binding.btnNext.setOnClickListener(v -> navigate(1));
        binding.btnAllQuestions.setOnClickListener(v -> actionsController.showQuestionGridDialog(
                questionIds, selectedAnswers, answerPayloads, currentIndex));
        binding.btnReportQuestion.setOnClickListener(v -> {
            Long qId = getCurrentQuestionId();
            if (qId != null) actionsController.showReportDialog(qId);
        });
        binding.btnAiExplain.setOnClickListener(v -> triggerAiExplanation("EXPLAIN"));
        binding.btnAiHint.setOnClickListener(v -> triggerAiExplanation("HINT"));
        binding.btnAiTrap.setOnClickListener(v -> triggerAiExplanation("TRAP_ANALYSIS"));
    }

    private void triggerAiExplanation(String mode) {
        Long qId = getCurrentQuestionId();
        if (qId != null) {
            actionsController.requestAiExplanation(qId, selectedAnswers.get(qId), mode);
        }
    }

    private boolean loadBackendReviewSnapshot() {
        BackendReviewSnapshotStore.Snapshot snapshot =
                BackendReviewSnapshotStore.loadSnapshot(this, examId);
        if (snapshot == null) return false;
        backendSessionId = snapshot.getSessionId();
        questionIds.clear();
        questionIds.addAll(snapshot.getQuestionIds());
        backendQuestionById.clear();
        backendQuestionById.putAll(snapshot.getQuestionsById());
        return !questionIds.isEmpty();
    }

    private void loadBackendAnswerKeys() {
        sessionContentRepository.getAnswerKeys(backendSessionId,
                new SessionContentRepository.RepositoryCallback<SessionAnswerKeysResponse>() {
                    @Override
                    public void onSuccess(SessionAnswerKeysResponse data) {
                        if (!isActivityAlive()) return;
                        backendAnswerKeyByQuestionId.clear();
                        for (QuestionAnswerKeyResponse q : data.getQuestions()) {
                            backendAnswerKeyByQuestionId.put(q.getQuestionId(), q);
                        }
                        showQuestion(currentIndex);
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        if (!isActivityAlive()) return;
                        if (error != null && "RESULT_NOT_RELEASED".equals(error.getCode())) {
                            answersLockedByPolicy = true;
                            binding.tvAnswersLockedBanner.setVisibility(View.VISIBLE);
                            showQuestion(currentIndex);
                            return;
                        }
                        if (error != null && "SESSION_FORBIDDEN".equals(error.getCode())) {
                            Log.w(TAG, "Cached session " + backendSessionId
                                    + " not owned by current user, falling back to local review");
                            BackendReviewSnapshotStore.clearSnapshot(ExamReviewActivity.this, examId);
                            backendSessionId = 0L;
                            backendReviewMode = false;
                            questionIds.clear();
                            loadQuestionsFromLocal();
                            if (currentIndex >= questionIds.size()) currentIndex = 0;
                            showQuestion(currentIndex);
                            return;
                        }
                        Toast.makeText(ExamReviewActivity.this,
                                getString(R.string.review_load_keys_error), Toast.LENGTH_SHORT).show();
                        showQuestion(currentIndex);
                    }
                });
    }

    private void loadQuestionsFromLocal() {
        List<Long> downloadedIds = offlineExamRepository.loadQuestionIds(this, examId);
        if (!downloadedIds.isEmpty()) {
            questionIds.addAll(downloadedIds);
            return;
        }
        Exam exam = LocalExamDataSource.getInstance().getExamDetail(this, examId);
        if (exam != null && exam.getQuestions() != null) {
            for (Exam.ExamQuestion eq : exam.getQuestions()) {
                questionIds.add(eq.getQuestionId());
            }
        }
    }

    private void showQuestion(int index) {
        if (index < 0 || index >= questionIds.size()) return;
        currentIndex = index;
        audioController.release();
        actionsController.resetAiExplanationState();

        Long questionId = questionIds.get(index);
        updateQuestionHeader(index);

        if (backendReviewMode) {
            SessionQuestionContentResponse backendQuestion = backendQuestionById.get(questionId);
            if (backendQuestion == null) {
                loadMissingBackendQuestion(questionId, index);
                return;
            }
            ExamQuestionModel model = ExamQuestionMapper.fromSessionContent(backendQuestion);
            QuestionAnswerKeyResponse answerKey = answersLockedByPolicy
                    ? null : backendAnswerKeyByQuestionId.get(questionId);
            QuestionGroup group = model != null ? model.getQuestionGroup() : null;
            if (audioController.needsProtectedAudioRefresh(
                    questionId, group, answersLockedByPolicy, backendSessionId)) {
                audioController.setRefreshInFlight(true);
                refreshProtectedAudioQuestion(questionId, index);
            } else {
                audioController.setRefreshInFlight(false);
            }
            renderQuestionModel(model, answerKey, true);
            return;
        }

        Question localQuestion = offlineExamRepository.isDownloaded(this, examId)
                ? offlineExamRepository.loadQuestion(this, examId, questionId)
                : LocalExamDataSource.getInstance().getQuestion(this, questionId);
        if (localQuestion == null) {
            showUnavailableQuestionState();
            return;
        }
        renderQuestionModel(
                ExamQuestionMapper.fromQuestion(localQuestion),
                QuestionAnswerKeyResponse.fromLocalQuestion(localQuestion),
                false);
    }

    private void updateQuestionHeader(int index) {
        int total = questionIds.size();
        binding.tvQuestionCounter.setText(getString(R.string.review_counter_format, index + 1, total));
        binding.tvQuestionBadge.setText(getString(R.string.review_question_label, index + 1));
        binding.progressReview.setProgress((int) (((index + 1) * 100.0) / total));
        binding.scrollContent.smoothScrollTo(0, 0);
        binding.btnPrevious.setEnabled(index > 0);
        binding.btnNext.setEnabled(index < total - 1);
    }

    private void renderQuestionModel(
            @Nullable ExamQuestionModel model,
            @Nullable QuestionAnswerKeyResponse answerKey,
            boolean isBackend
    ) {
        if (model == null) {
            showUnavailableQuestionState();
            return;
        }
        long questionId = model.getId();
        Long selectedOptionId = selectedAnswers.get(questionId);
        Map<String, Object> userPayload = answerPayloads.get(questionId);
        boolean isAnswered = ExamReviewEvaluator.isQuestionAnswered(
                model.getQuestionType(), selectedOptionId, userPayload, model);

        binding.tvUnansweredBadge.setVisibility(isAnswered ? View.GONE : View.VISIBLE);
        bindPassageAndAudio(model.getQuestionGroup());
        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestionText, model.getContent());
        AvatarLoader.loadMediaImage(this, binding.ivQuestionImage, model.getImageUrl());

        optionRenderer.render(
                binding.llOptions, model, isAnswered ? selectedOptionId : null, userPayload, answerKey);

        String explanation = answerKey != null ? answerKey.getExplanation() : model.getExplanation();
        if (isBackend && answersLockedByPolicy) {
            explanation = "Lời giải chi tiết sẽ hiển thị sau khi kết quả được công bố.";
            binding.btnAiExplain.setVisibility(View.GONE);
            binding.llAiTutorModes.setVisibility(View.GONE);
        } else {
            if (isBackend) {
                binding.btnAiExplain.setVisibility(View.VISIBLE);
                binding.llAiTutorModes.setVisibility(View.VISIBLE);
            }
            if (UiUtils.isBlank(explanation)) {
                explanation = getString(R.string.review_explanation_placeholder);
            }
        }
        KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation, explanation);
    }

    private void showUnavailableQuestionState() {
        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestionText,
                getString(R.string.review_question_unavailable));
        binding.ivQuestionImage.setVisibility(View.GONE);
        binding.tvUnansweredBadge.setVisibility(View.GONE);
        ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
        KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation,
                getString(R.string.review_explanation_placeholder));
    }

    private void bindPassageAndAudio(@Nullable QuestionGroup group) {
        audioController.bind(group, answersLockedByPolicy);
        ExamFormatUiHelper.bindPassageWidget(
                this, binding.cardPassage, binding.tvPassageTitle, binding.tvPassageText,
                binding.wvPassageMath, binding.ivPassageImage, group);
    }

    private void refreshProtectedAudioQuestion(long questionId, int expectedIndex) {
        audioController.markQuestionRefreshed(questionId);
        fetchBackendQuestion(questionId,
                data -> {
                    audioController.setRefreshInFlight(false);
                    if (isStillAtQuestion(expectedIndex, questionId) && data != null) {
                        bindPassageAndAudio(data.getQuestionGroup());
                    }
                },
                () -> {
                    audioController.setRefreshInFlight(false);
                    if (currentIndex == expectedIndex) {
                        SessionQuestionContentResponse cached = backendQuestionById.get(questionId);
                        audioController.bind(
                                cached != null ? cached.getQuestionGroup() : null, answersLockedByPolicy);
                    }
                });
    }

    private void loadMissingBackendQuestion(long questionId, int expectedIndex) {
        fetchBackendQuestion(questionId,
                data -> {
                    if (currentIndex == expectedIndex) showQuestion(expectedIndex);
                },
                () -> {
                    if (currentIndex == expectedIndex) {
                        Toast.makeText(this, getString(R.string.review_load_question_error),
                                Toast.LENGTH_SHORT).show();
                        showUnavailableQuestionState();
                    }
                });
    }

    private void fetchBackendQuestion(
            long questionId,
            Consumer<SessionQuestionContentResponse> onSuccess,
            Runnable onError
    ) {
        sessionContentRepository.getQuestion(backendSessionId, questionId,
                new SessionContentRepository.RepositoryCallback<SessionQuestionContentResponse>() {
                    @Override
                    public void onSuccess(SessionQuestionContentResponse data) {
                        if (data != null) backendQuestionById.put(questionId, data);
                        if (isActivityAlive()) onSuccess.accept(data);
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        if (isActivityAlive()) onError.run();
                    }
                });
    }

    @Override public boolean isStillAtQuestion(long questionId) {
        return isStillAtQuestion(currentIndex, questionId);
    }

    @Override public void onSelectQuestionIndex(int position) { showQuestion(position); }

    private void navigate(int direction) {
        int next = currentIndex + direction;
        if (next >= 0 && next < questionIds.size()) showQuestion(next);
    }

    @Nullable private Long getCurrentQuestionId() {
        return currentIndex >= 0 && currentIndex < questionIds.size()
                ? questionIds.get(currentIndex) : null;
    }

    static boolean matchesShortAnswer(String userAnswer, String correctAnswer) {
        return ExamReviewEvaluator.matchesShortAnswer(userAnswer, correctAnswer);
    }

    private boolean isStillAtQuestion(int expectedIndex, Long questionId) {
        return currentIndex == expectedIndex && currentIndex >= 0
                && currentIndex < questionIds.size() && questionId.equals(questionIds.get(currentIndex));
    }

    private boolean isActivityAlive() { return binding != null && !isFinishing() && !isDestroyed(); }

    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_CURRENT_INDEX, currentIndex);
    }

    @Override protected void onPause() {
        super.onPause();
        if (audioController != null) audioController.release();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (audioController != null) audioController.release();
        if (binding != null) {
            ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
            KaTeXHelper.destroyWebView(binding.wvPassageMath);
            KaTeXHelper.destroyWebView(binding.wvQuestionMath);
            KaTeXHelper.destroyWebView(binding.wvExplanationMath);
            KaTeXHelper.destroyWebView(binding.wvAiExplanationMath);
            binding = null;
        }
        if (offlineExamRepository != null) offlineExamRepository.clearDecryptedAudioCache(this, examId);
    }
}
