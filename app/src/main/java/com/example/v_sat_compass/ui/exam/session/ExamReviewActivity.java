package com.example.v_sat_compass.ui.exam.session;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.local.LocalExamDataSource;
import com.example.v_sat_compass.data.model.AiExplainResponse;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.data.model.session.QuestionAnswerKeyResponse;
import com.example.v_sat_compass.data.model.session.QuestionOptionContentResponse;
import com.example.v_sat_compass.data.model.session.SessionAnswerKeysResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.data.repository.AiExplanationRepository;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.data.repository.SessionContentRepository;
import com.example.v_sat_compass.data.repository.TicketRepository;
import com.example.v_sat_compass.databinding.ActivityExamReviewBinding;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UserRoleHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ExamReviewActivity extends AppCompatActivity {

    private static final String TAG = "ExamReviewActivity";
    private static final String BACKEND_REVIEW_PREFS = "vsat_backend_review";
    private static final String PREF_SESSION_PREFIX = "session_id_";
    private static final String PREF_QUESTION_IDS_PREFIX = "question_ids_";
    private static final String PREF_QUESTIONS_PREFIX = "questions_";
    private static final String PREF_ANSWER_PAYLOADS_PREFIX = "answer_payloads_";

    private String perUserKey(String prefix, long examId) {
        return prefix + UserRoleHelper.getUserId() + "_" + examId;
    }

    public static final String EXTRA_EXAM_ID = "review_exam_id";
    public static final String EXTRA_SELECTED_ANSWERS_JSON = "review_selected_answers_json";
    public static final String EXTRA_ANSWER_PAYLOADS_JSON = "review_answer_payloads_json";

    private static final String KEY_CURRENT_INDEX = "review_current_index";

    private ActivityExamReviewBinding binding;

    private long examId;
    /** questionId -> selectedOptionId (for SINGLE_CHOICE & fallback) */
    private Map<Long, Long> selectedAnswers = new HashMap<>();
    /** questionId -> answerPayload map (for TRUE_FALSE, MATCHING, SHORT_ANSWER) */
    private Map<Long, Map<String, Object>> answerPayloads = new HashMap<>();

    private List<Long> questionIds = new ArrayList<>();
    private int currentIndex = 0;
    private long backendSessionId;
    private boolean backendReviewMode;
    private boolean answersLockedByPolicy = false;
    private SessionContentRepository sessionContentRepository;
    private OfflineExamRepository offlineExamRepository;
    private TicketRepository ticketRepository;
    private AiExplanationRepository aiExplanationRepository;
    private final Map<Long, SessionQuestionContentResponse> backendQuestionById = new HashMap<>();
    private final Map<Long, QuestionAnswerKeyResponse> backendAnswerKeyByQuestionId = new HashMap<>();
    private final Set<Long> refreshedProtectedAudioQuestionIds = new HashSet<>();
    private boolean reviewAudioRefreshInFlight = false;
    private MediaPlayer reviewMediaPlayer;
    private String currentReviewAudioUrl;
    private boolean isReviewAudioPlaying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityExamReviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        examId = getIntent().getLongExtra(EXTRA_EXAM_ID, 0);
        String answersJson = getIntent().getStringExtra(EXTRA_SELECTED_ANSWERS_JSON);
        String payloadsJson = getIntent().getStringExtra(EXTRA_ANSWER_PAYLOADS_JSON);

        if (examId == 0) {
            Log.e(TAG, "onCreate() called with invalid examId=0");
            Toast.makeText(this, getString(R.string.review_question_load_error), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (answersJson != null && !answersJson.isEmpty()) {
            try {
                Type type = new TypeToken<HashMap<Long, Long>>() {}.getType();
                Map<Long, Long> parsed = new Gson().fromJson(answersJson, type);
                if (parsed != null) selectedAnswers = parsed;
            } catch (JsonSyntaxException e) {
                Log.w(TAG, "onCreate() failed to parse selectedAnswers JSON", e);
            }
        }

        if (payloadsJson == null || payloadsJson.isEmpty()) {
            SharedPreferences prefs = getSharedPreferences(BACKEND_REVIEW_PREFS, MODE_PRIVATE);
            payloadsJson = prefs.getString(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId), null);
        }
        if (payloadsJson != null && !payloadsJson.isEmpty()) {
            try {
                Type type = new TypeToken<HashMap<Long, Map<String, Object>>>() {}.getType();
                Map<Long, Map<String, Object>> parsedPayloads = new Gson().fromJson(payloadsJson, type);
                if (parsedPayloads != null) answerPayloads = parsedPayloads;
            } catch (JsonSyntaxException e) {
                Log.w(TAG, "onCreate() failed to parse answerPayloads JSON", e);
            }
        }

        sessionContentRepository = new SessionContentRepository();
        offlineExamRepository = OfflineExamRepository.getInstance();
        ticketRepository = new TicketRepository();
        aiExplanationRepository = new AiExplanationRepository();
        backendReviewMode = ApiClient.USE_BACKEND_EXAM_CONTENT && loadBackendReviewSnapshot();
        if (!backendReviewMode) {
            loadQuestionsFromLocal();
        }

        if (questionIds.isEmpty()) {
            Log.w(TAG, "onCreate() no questions loaded for examId=" + examId);
            Toast.makeText(this, getString(R.string.review_question_load_error), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (savedInstanceState != null) {
            currentIndex = savedInstanceState.getInt(KEY_CURRENT_INDEX, 0);
            if (currentIndex >= questionIds.size()) currentIndex = 0;
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnPrevious.setOnClickListener(v -> navigate(-1));
        binding.btnNext.setOnClickListener(v -> navigate(1));
        binding.btnAllQuestions.setOnClickListener(v -> showQuestionGridDialog());
        binding.btnReportQuestion.setOnClickListener(v -> showReportDialog());
        binding.btnAiExplain.setOnClickListener(v -> requestAiExplanation("EXPLAIN"));
        binding.btnAiHint.setOnClickListener(v -> requestAiExplanation("HINT"));
        binding.btnAiTrap.setOnClickListener(v -> requestAiExplanation("TRAP_ANALYSIS"));

        if (backendReviewMode) {
            loadBackendAnswerKeys();
        } else {
            showQuestion(currentIndex);
        }
    }

    private boolean loadBackendReviewSnapshot() {
        SharedPreferences prefs = getSharedPreferences(BACKEND_REVIEW_PREFS, MODE_PRIVATE);
        backendSessionId = prefs.getLong(perUserKey(PREF_SESSION_PREFIX, examId), 0L);
        String questionIdsJson = prefs.getString(perUserKey(PREF_QUESTION_IDS_PREFIX, examId), null);
        String questionsJson = prefs.getString(perUserKey(PREF_QUESTIONS_PREFIX, examId), null);
        if (backendSessionId == 0L) {
            return false;
        }

        try {
            questionIds.clear();
            backendQuestionById.clear();

            if (questionIdsJson != null && !questionIdsJson.isEmpty()) {
                Type questionIdsType = new TypeToken<ArrayList<Long>>() {}.getType();
                List<Long> parsedQuestionIds = new Gson().fromJson(questionIdsJson, questionIdsType);
                if (parsedQuestionIds != null) {
                    questionIds.addAll(parsedQuestionIds);
                }
            }

            if (questionsJson != null && !questionsJson.isEmpty()) {
                Type type = new TypeToken<ArrayList<SessionQuestionContentResponse>>() {}.getType();
                List<SessionQuestionContentResponse> questions = new Gson().fromJson(questionsJson, type);
                if (questions != null) {
                    for (SessionQuestionContentResponse question : questions) {
                        Long questionId = question.getId();
                        if (!questionIds.contains(questionId)) {
                            questionIds.add(questionId);
                        }
                        backendQuestionById.put(questionId, question);
                    }
                }
            }
            return !questionIds.isEmpty();
        } catch (JsonSyntaxException e) {
            Log.w(TAG, "loadBackendReviewSnapshot() failed to parse backend questions", e);
            return false;
        }
    }

    private void loadBackendAnswerKeys() {
        sessionContentRepository.getAnswerKeys(backendSessionId,
                new SessionContentRepository.RepositoryCallback<SessionAnswerKeysResponse>() {
                    @Override
                    public void onSuccess(SessionAnswerKeysResponse data) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        backendAnswerKeyByQuestionId.clear();
                        for (QuestionAnswerKeyResponse question : data.getQuestions()) {
                            backendAnswerKeyByQuestionId.put(question.getQuestionId(), question);
                        }
                        showQuestion(currentIndex);
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (error != null && "RESULT_NOT_RELEASED".equals(error.getCode())) {
                            answersLockedByPolicy = true;
                            binding.tvAnswersLockedBanner.setVisibility(View.VISIBLE);
                            showQuestion(currentIndex);
                            return;
                        }
                        if (error != null && "SESSION_FORBIDDEN".equals(error.getCode())) {
                            Log.w(TAG, "loadBackendAnswerKeys() cached session "
                                    + backendSessionId + " not owned by current user, falling back to local review");
                            clearBackendReviewSnapshot();
                            backendSessionId = 0L;
                            backendReviewMode = false;
                            loadQuestionsFromLocal();
                            showQuestion(currentIndex);
                            return;
                        }
                        Toast.makeText(ExamReviewActivity.this,
                                getString(R.string.review_load_keys_error),
                                Toast.LENGTH_SHORT).show();
                        showQuestion(currentIndex);
                    }
                });
    }

    private void clearBackendReviewSnapshot() {
        SharedPreferences prefs = getSharedPreferences(BACKEND_REVIEW_PREFS, MODE_PRIVATE);
        prefs.edit()
                .remove(perUserKey(PREF_SESSION_PREFIX, examId))
                .remove(perUserKey(PREF_QUESTION_IDS_PREFIX, examId))
                .remove(perUserKey(PREF_QUESTIONS_PREFIX, examId))
                .remove(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId))
                .apply();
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

    private void bindPassageWidget(QuestionGroup group) {
        bindReviewAudio(group);
        boolean hasImage = group != null && group.getImageUrl() != null && !group.getImageUrl().trim().isEmpty();
        if (group != null && (group.getTitle() != null || group.getPassageText() != null || hasImage)) {
            binding.cardPassage.setVisibility(View.VISIBLE);
            String title = group.getTitle() != null && !group.getTitle().trim().isEmpty()
                    ? group.getTitle()
                    : "NGỮ LIỆU CHUNG / ĐỌC HIỂU";
            binding.tvPassageTitle.setText(title);
            String text = group.getPassageText() != null ? group.getPassageText() : "";
            KaTeXHelper.renderOrText(binding.wvPassageMath, binding.tvPassageText, text);
            AvatarLoader.loadMediaImage(this, binding.ivPassageImage, group.getImageUrl());
        } else {
            binding.cardPassage.setVisibility(View.GONE);
            binding.ivPassageImage.setVisibility(View.GONE);
        }
    }

    private void bindReviewAudio(QuestionGroup group) {
        if (group == null) {
            binding.layoutReviewAudio.setVisibility(View.GONE);
            return;
        }
        boolean hasAudioUrl = group.getAudioUrl() != null && !group.getAudioUrl().trim().isEmpty();
        File localAudio = group.getId() != null
                ? offlineExamRepository.getDecryptedAudioFile(this, examId, group.getId())
                : null;
        boolean hasLocalAudio = localAudio != null && localAudio.exists();

        if (hasAudioUrl || hasLocalAudio) {
            binding.layoutReviewAudio.setVisibility(View.VISIBLE);
            binding.btnReviewAudioPlayPause.setEnabled(true);
            binding.btnReviewAudioPlayPause.setText(isReviewAudioPlaying ? "Tạm dừng" : "Nghe Audio");
            binding.tvReviewAudioStatus.setText(isReviewAudioPlaying ? "Đang phát audio…" : "Audio bài nghe");
            binding.btnReviewAudioPlayPause.setOnClickListener(v -> handleReviewAudioPlayPause(group));
        } else if (group.isAudioProtected()) {
            binding.layoutReviewAudio.setVisibility(View.VISIBLE);
            binding.btnReviewAudioPlayPause.setEnabled(false);
            if (answersLockedByPolicy) {
                binding.btnReviewAudioPlayPause.setText("Audio khóa");
                binding.tvReviewAudioStatus.setText("Audio sẽ mở sau khi đáp án được công bố");
            } else if (reviewAudioRefreshInFlight) {
                binding.btnReviewAudioPlayPause.setText("Đang tải…");
                binding.tvReviewAudioStatus.setText("Đang tải audio bài nghe…");
            } else {
                binding.btnReviewAudioPlayPause.setText("Không khả dụng");
                binding.tvReviewAudioStatus.setText("Audio bảo vệ hiện không khả dụng");
            }
            binding.btnReviewAudioPlayPause.setOnClickListener(null);
        } else {
            binding.layoutReviewAudio.setVisibility(View.GONE);
        }
    }

    private void handleReviewAudioPlayPause(QuestionGroup group) {
        if (group == null) return;
        String audioUrl = group.getAudioUrl() != null ? group.getAudioUrl().trim() : "";
        long groupId = group.getId() != null ? group.getId() : (long) Math.abs(audioUrl.hashCode());
        File localAudio = offlineExamRepository.getDecryptedAudioFile(this, examId, groupId);
        boolean hasLocalAudio = localAudio != null && localAudio.exists();
        if (audioUrl.isEmpty() && !hasLocalAudio) return;
        String audioKey = hasLocalAudio ? localAudio.getAbsolutePath() : audioUrl;

        if (isReviewAudioPlaying) {
            if (reviewMediaPlayer != null) {
                try {
                    reviewMediaPlayer.pause();
                } catch (Exception ignored) {}
            }
            isReviewAudioPlaying = false;
            binding.btnReviewAudioPlayPause.setText("Tiếp tục");
            binding.tvReviewAudioStatus.setText("Tạm dừng");
        } else {
            if (reviewMediaPlayer != null && audioKey.equals(currentReviewAudioUrl)) {
                try {
                    reviewMediaPlayer.start();
                    isReviewAudioPlaying = true;
                    binding.btnReviewAudioPlayPause.setText("Tạm dừng");
                    binding.tvReviewAudioStatus.setText("Đang phát audio…");
                    return;
                } catch (Exception ignored) {}
            }

            releaseReviewMediaPlayer();
            currentReviewAudioUrl = audioKey;
            reviewMediaPlayer = new MediaPlayer();
            try {
                String dataSource = hasLocalAudio
                        ? localAudio.getAbsolutePath()
                        : OfflineExamRepository.resolveAudioUrl(audioUrl);
                reviewMediaPlayer.setDataSource(dataSource);
                binding.tvReviewAudioStatus.setText("Đang tải audio…");
                reviewMediaPlayer.setOnPreparedListener(mp -> {
                    if (binding == null || isFinishing() || isDestroyed() || mp != reviewMediaPlayer) {
                        try { mp.release(); } catch (Exception ignored) {}
                        return;
                    }
                    mp.start();
                    isReviewAudioPlaying = true;
                    binding.btnReviewAudioPlayPause.setText("Tạm dừng");
                    binding.tvReviewAudioStatus.setText("Đang phát audio…");
                });
                reviewMediaPlayer.setOnCompletionListener(mp -> {
                    isReviewAudioPlaying = false;
                    if (binding != null && !isFinishing() && !isDestroyed()) {
                        binding.btnReviewAudioPlayPause.setText("Nghe lại");
                        binding.tvReviewAudioStatus.setText("Đã phát xong");
                    }
                });
                reviewMediaPlayer.setOnErrorListener((mp, what, extra) -> {
                    isReviewAudioPlaying = false;
                    if (binding != null && !isFinishing() && !isDestroyed()) {
                        binding.btnReviewAudioPlayPause.setText("Lỗi phát audio");
                        binding.tvReviewAudioStatus.setText("Lỗi phát audio");
                    }
                    return true;
                });
                reviewMediaPlayer.prepareAsync();
            } catch (Exception e) {
                isReviewAudioPlaying = false;
                if (binding != null && !isFinishing() && !isDestroyed()) {
                    binding.btnReviewAudioPlayPause.setText("Lỗi phát audio");
                    binding.tvReviewAudioStatus.setText("Lỗi phát audio");
                }
            }
        }
    }

    private void releaseReviewMediaPlayer() {
        if (reviewMediaPlayer != null) {
            try {
                if (reviewMediaPlayer.isPlaying()) {
                    reviewMediaPlayer.stop();
                }
                reviewMediaPlayer.release();
            } catch (Exception ignored) {}
            reviewMediaPlayer = null;
        }
        isReviewAudioPlaying = false;
        currentReviewAudioUrl = null;
        if (binding != null) {
            binding.btnReviewAudioPlayPause.setText("Nghe Audio");
            binding.tvReviewAudioStatus.setText("Audio bài nghe");
        }
    }

    private void showQuestion(int index) {
        if (backendReviewMode) {
            showBackendQuestion(index);
            return;
        }

        if (index < 0 || index >= questionIds.size()) return;
        currentIndex = index;
        releaseReviewMediaPlayer();

        Long questionId = questionIds.get(index);
        resetAiExplanationState();
        Question question = offlineExamRepository.isDownloaded(this, examId)
                ? offlineExamRepository.loadQuestion(this, examId, questionId)
                : LocalExamDataSource.getInstance().getQuestion(this, questionId);

        int total = questionIds.size();
        binding.tvQuestionCounter.setText(getString(R.string.review_counter_format, index + 1, total));
        binding.tvQuestionBadge.setText(getString(R.string.review_question_label, index + 1));
        binding.progressReview.setProgress((int) (((index + 1) * 100.0) / total));
        binding.scrollContent.smoothScrollTo(0, 0);
        binding.btnPrevious.setEnabled(index > 0);
        binding.btnNext.setEnabled(index < total - 1);

        if (question == null) {
            KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestionText,
                    getString(R.string.review_question_unavailable));
            binding.ivQuestionImage.setVisibility(View.GONE);
            binding.tvUnansweredBadge.setVisibility(View.GONE);
            binding.llOptions.removeAllViews();
            KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation,
                    getString(R.string.review_explanation_placeholder));
            return;
        }

        String qType = resolveQuestionType(question, null);
        Long selectedOptionId = selectedAnswers.get(questionId);
        Map<String, Object> userPayload = answerPayloads.get(questionId);
        boolean isAnswered = isQuestionAnswered(qType, selectedOptionId, userPayload,
                optId -> optionExistsInQuestion(question, optId));

        binding.tvUnansweredBadge.setVisibility(isAnswered ? View.GONE : View.VISIBLE);
        bindPassageWidget(question.getQuestionGroup());
        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestionText, question.getQuestionText());
        AvatarLoader.loadMediaImage(this, binding.ivQuestionImage, question.getImageUrl());

        buildLocalOptionViews(question, qType, isAnswered ? selectedOptionId : null, userPayload);

        String explanation = question.getExplanation();
        if (explanation == null || explanation.trim().isEmpty()) {
            explanation = getString(R.string.review_explanation_placeholder);
        }
        KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation, explanation);
    }

    private void showBackendQuestion(int index) {
        if (index < 0 || index >= questionIds.size()) return;
        currentIndex = index;
        releaseReviewMediaPlayer();

        Long questionId = questionIds.get(index);
        resetAiExplanationState();
        SessionQuestionContentResponse question = backendQuestionById.get(questionId);

        int total = questionIds.size();
        binding.tvQuestionCounter.setText(getString(R.string.review_counter_format, index + 1, total));
        binding.tvQuestionBadge.setText(getString(R.string.review_question_label, index + 1));
        binding.progressReview.setProgress((int) (((index + 1) * 100.0) / total));
        binding.scrollContent.smoothScrollTo(0, 0);
        binding.btnPrevious.setEnabled(index > 0);
        binding.btnNext.setEnabled(index < total - 1);

        if (question == null) {
            loadMissingBackendQuestion(questionId, index);
            return;
        }

        String qType = resolveQuestionType(null, question);
        Long selectedOptionId = selectedAnswers.get(questionId);
        Map<String, Object> userPayload = answerPayloads.get(questionId);
        boolean isAnswered = isQuestionAnswered(qType, selectedOptionId, userPayload,
                optId -> optionExistsInBackendQuestion(question, optId));

        binding.tvUnansweredBadge.setVisibility(isAnswered ? View.GONE : View.VISIBLE);
        QuestionGroup group = question.getQuestionGroup();
        boolean needsProtectedAudioRefresh = group != null
                && group.isAudioProtected()
                && (group.getAudioUrl() == null || group.getAudioUrl().trim().isEmpty())
                && !answersLockedByPolicy
                && backendSessionId > 0L
                && !refreshedProtectedAudioQuestionIds.contains(questionId);
        if (needsProtectedAudioRefresh) {
            reviewAudioRefreshInFlight = true;
            refreshProtectedAudioQuestion(questionId, index);
        } else {
            reviewAudioRefreshInFlight = false;
        }
        bindPassageWidget(group);
        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestionText, question.getContent());
        AvatarLoader.loadMediaImage(this, binding.ivQuestionImage, question.getImageUrl());

        QuestionAnswerKeyResponse answerKey = answersLockedByPolicy
                ? null
                : backendAnswerKeyByQuestionId.get(questionId);
        buildBackendOptionViews(question, qType, isAnswered ? selectedOptionId : null, userPayload, answerKey);

        String explanation = answerKey != null ? answerKey.getExplanation() : null;
        if (answersLockedByPolicy) {
            explanation = "Lời giải chi tiết sẽ hiển thị sau khi kết quả được công bố.";
            binding.btnAiExplain.setVisibility(View.GONE);
            binding.llAiTutorModes.setVisibility(View.GONE);
        } else {
            binding.btnAiExplain.setVisibility(View.VISIBLE);
            binding.llAiTutorModes.setVisibility(View.VISIBLE);
            if (explanation == null || explanation.trim().isEmpty()) {
                explanation = getString(R.string.review_explanation_placeholder);
            }
        }
        KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation, explanation);
    }

    private interface OptionIdChecker {
        boolean exists(Long optionId);
    }

    private boolean isQuestionAnswered(
            String qType,
            Long selectedOptionId,
            Map<String, Object> payload,
            OptionIdChecker optionExists
    ) {
        if ("TRUE_FALSE".equalsIgnoreCase(qType) || "MATCHING".equalsIgnoreCase(qType)) {
            return payload != null && !payload.isEmpty();
        }
        if ("SHORT_ANSWER".equalsIgnoreCase(qType) || "FILL_IN_BLANK".equalsIgnoreCase(qType)) {
            String sa = extractShortAnswer(payload);
            return sa != null && !sa.isEmpty();
        }
        return selectedOptionId != null && optionExists.exists(selectedOptionId);
    }

    private boolean optionExistsInBackendQuestion(SessionQuestionContentResponse question, Long optionId) {
        if (question.getOptions() == null || optionId == null) return false;
        for (QuestionOptionContentResponse opt : question.getOptions()) {
            if (optionId.equals(opt.getId())) return true;
        }
        return false;
    }

    private boolean optionExistsInQuestion(Question question, Long optionId) {
        if (question.getOptions() == null || optionId == null) return false;
        for (Question.Option opt : question.getOptions()) {
            if (optionId.equals(opt.getId())) return true;
        }
        return false;
    }

    private void refreshProtectedAudioQuestion(Long questionId, int expectedIndex) {
        refreshedProtectedAudioQuestionIds.add(questionId);
        sessionContentRepository.getQuestion(backendSessionId, questionId,
                new SessionContentRepository.RepositoryCallback<SessionQuestionContentResponse>() {
                    @Override
                    public void onSuccess(SessionQuestionContentResponse data) {
                        reviewAudioRefreshInFlight = false;
                        if (data != null) {
                            backendQuestionById.put(questionId, data);
                        }
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (currentIndex == expectedIndex && currentIndex >= 0
                                && currentIndex < questionIds.size()
                                && questionId.equals(questionIds.get(currentIndex))
                                && data != null) {
                            bindPassageWidget(data.getQuestionGroup());
                        }
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        reviewAudioRefreshInFlight = false;
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (currentIndex == expectedIndex) {
                            SessionQuestionContentResponse cached = backendQuestionById.get(questionId);
                            bindReviewAudio(cached != null ? cached.getQuestionGroup() : null);
                        }
                    }
                });
    }

    private void loadMissingBackendQuestion(Long questionId, int index) {
        final int expectedIndex = index;
        sessionContentRepository.getQuestion(backendSessionId, questionId,
                new SessionContentRepository.RepositoryCallback<SessionQuestionContentResponse>() {
                    @Override
                    public void onSuccess(SessionQuestionContentResponse data) {
                        if (data != null) {
                            backendQuestionById.put(questionId, data);
                        }
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (currentIndex == expectedIndex) {
                            showBackendQuestion(expectedIndex);
                        }
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (currentIndex != expectedIndex) return;
                        Toast.makeText(ExamReviewActivity.this,
                                getString(R.string.review_load_question_error),
                                Toast.LENGTH_SHORT).show();
                        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestionText,
                                getString(R.string.review_question_unavailable));
                        binding.ivQuestionImage.setVisibility(View.GONE);
                        binding.tvUnansweredBadge.setVisibility(View.GONE);
                        binding.llOptions.removeAllViews();
                        KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation,
                                getString(R.string.review_explanation_placeholder));
                    }
                });
    }

    private String resolveQuestionType(Question q, SessionQuestionContentResponse bq) {
        if (q != null && q.getQuestionType() != null && !q.getQuestionType().isEmpty()) {
            return q.getQuestionType().toUpperCase(Locale.ROOT);
        }
        if (bq != null && bq.getQuestionType() != null && !bq.getQuestionType().isEmpty()) {
            return bq.getQuestionType().toUpperCase(Locale.ROOT);
        }
        String code = q != null ? q.getQuestionCode() : (bq != null ? bq.getQuestionCode() : "");
        if (code != null) {
            String upper = code.toUpperCase(Locale.ROOT);
            if (upper.contains("TF") || upper.contains("TRUE_FALSE")) return "TRUE_FALSE";
            if (upper.contains("MATCH")) return "MATCHING";
            if (upper.contains("SA") || upper.contains("SHORT")) return "SHORT_ANSWER";
        }
        return "SINGLE_CHOICE";
    }

    private View createFormatBadge(String title, int textColorRes, int bgColorRes) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(12);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(this, textColorRes));
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setColor(ContextCompat.getColor(this, bgColorRes));
        gd.setCornerRadius(dpToPx(6));
        tv.setBackground(gd);
        tv.setPadding(dpToPx(10), dpToPx(5), dpToPx(10), dpToPx(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dpToPx(12);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void addFormatBadgeForType(String qType) {
        if ("TRUE_FALSE".equalsIgnoreCase(qType)) {
            binding.llOptions.addView(createFormatBadge(
                    "PHẦN 1: CÂU HỎI ĐÚNG / SAI (4 Ý)", R.color.badge_tf_text, R.color.badge_tf_bg));
        } else if ("MATCHING".equalsIgnoreCase(qType)) {
            binding.llOptions.addView(createFormatBadge(
                    "PHẦN 3: GHÉP HỢP (NỐI CẶP)", R.color.badge_match_text, R.color.badge_match_bg));
        } else if ("SHORT_ANSWER".equalsIgnoreCase(qType) || "FILL_IN_BLANK".equalsIgnoreCase(qType)) {
            binding.llOptions.addView(createFormatBadge(
                    "PHẦN 4: ĐIỀN SỐ / TRẢ LỜI NGẮN", R.color.badge_sa_text, R.color.badge_sa_bg));
        } else {
            binding.llOptions.addView(createFormatBadge(
                    "PHẦN 2: TRẮC NGHIỆM 4 LỰA CHỌN", R.color.badge_sc_text, R.color.badge_sc_bg));
        }
    }

    private static class ReviewOptionRow {
        final Long id;
        final String label;
        final String text;
        final String imageUrl;

        ReviewOptionRow(Long id, String label, String text, String imageUrl) {
            this.id = id;
            this.label = label;
            this.text = text;
            this.imageUrl = imageUrl;
        }
    }

    private void buildBackendOptionViews(
            SessionQuestionContentResponse question,
            String qType,
            Long selectedOptionId,
            Map<String, Object> userPayload,
            QuestionAnswerKeyResponse answerKey
    ) {
        binding.llOptions.removeAllViews();
        addFormatBadgeForType(qType);

        List<ReviewOptionRow> rows = new ArrayList<>();
        List<QuestionOptionContentResponse> opts = question.getOptions();
        if (opts != null) {
            for (int i = 0; i < opts.size(); i++) {
                QuestionOptionContentResponse o = opts.get(i);
                String label = "TRUE_FALSE".equalsIgnoreCase(qType)
                        ? String.valueOf((char) ('a' + i))
                        : ("MATCHING".equalsIgnoreCase(qType)
                        ? String.valueOf(i + 1)
                        : String.valueOf((char) ('A' + i)));
                rows.add(new ReviewOptionRow(o.getId(), label, o.getContent(), o.getImageUrl()));
            }
        }

        List<String> matchingLegendLines = new ArrayList<>();
        if (question.getMatchingChoices() != null) {
            for (SessionQuestionContentResponse.MatchingChoiceDto ch : question.getMatchingChoices()) {
                if (ch != null && ch.getKey() != null && ch.getText() != null
                        && !ch.getText().trim().isEmpty()
                        && !ch.getText().trim().equalsIgnoreCase(ch.getKey().trim())) {
                    matchingLegendLines.add(ch.getKey().trim() + ". " + ch.getText().trim());
                }
            }
        }

        renderReviewByFormat(qType, rows, matchingLegendLines, selectedOptionId, userPayload, answerKey);
    }

    private void buildLocalOptionViews(
            Question question,
            String qType,
            Long selectedOptionId,
            Map<String, Object> userPayload
    ) {
        binding.llOptions.removeAllViews();
        addFormatBadgeForType(qType);

        List<ReviewOptionRow> rows = new ArrayList<>();
        List<Question.Option> opts = question.getOptions();
        if (opts != null) {
            for (int i = 0; i < opts.size(); i++) {
                Question.Option o = opts.get(i);
                String fallbackLabel = "TRUE_FALSE".equalsIgnoreCase(qType)
                        ? String.valueOf((char) ('a' + i))
                        : ("MATCHING".equalsIgnoreCase(qType)
                        ? String.valueOf(i + 1)
                        : String.valueOf((char) ('A' + i)));
                String label = o.getOptionLabel() != null && !o.getOptionLabel().trim().isEmpty()
                        ? o.getOptionLabel().trim()
                        : fallbackLabel;
                rows.add(new ReviewOptionRow(o.getId(), label, o.getOptionText(), o.getImageUrl()));
            }
        }

        List<String> matchingLegendLines = new ArrayList<>();
        if (question.getMatchingChoices() != null) {
            for (Question.MatchingChoice ch : question.getMatchingChoices()) {
                if (ch != null && ch.getKey() != null && ch.getText() != null
                        && !ch.getText().trim().isEmpty()
                        && !ch.getText().trim().equalsIgnoreCase(ch.getKey().trim())) {
                    matchingLegendLines.add(ch.getKey().trim() + ". " + ch.getText().trim());
                }
            }
        }

        QuestionAnswerKeyResponse localKey = QuestionAnswerKeyResponse.fromLocalQuestion(question);
        renderReviewByFormat(qType, rows, matchingLegendLines, selectedOptionId, userPayload, localKey);
    }

    private void renderReviewByFormat(
            String qType,
            List<ReviewOptionRow> rows,
            List<String> matchingLegendLines,
            Long selectedOptionId,
            Map<String, Object> userPayload,
            QuestionAnswerKeyResponse answerKey
    ) {
        if ("TRUE_FALSE".equalsIgnoreCase(qType)) {
            renderTrueFalseReview(rows, userPayload, answerKey);
        } else if ("MATCHING".equalsIgnoreCase(qType)) {
            renderMatchingReview(rows, matchingLegendLines, userPayload, answerKey);
        } else if ("SHORT_ANSWER".equalsIgnoreCase(qType) || "FILL_IN_BLANK".equalsIgnoreCase(qType)) {
            renderShortAnswerReview(userPayload, answerKey);
        } else {
            renderSingleChoiceReview(rows, selectedOptionId, answerKey);
        }
    }

    private void renderTrueFalseReview(
            List<ReviewOptionRow> rows,
            Map<String, Object> userPayload,
            QuestionAnswerKeyResponse answerKey
    ) {
        Map<String, Boolean> correctMap = answerKey != null ? answerKey.getCorrectTrueFalse() : new HashMap<>();

        for (int i = 0; i < rows.size(); i++) {
            ReviewOptionRow row = rows.get(i);
            String propKey = row.label.toLowerCase(Locale.ROOT);
            Boolean userChoice = extractBooleanChoice(userPayload, propKey, row.label);
            Boolean correctChoice = lookupBoolean(correctMap, propKey, row.label);

            boolean hasKey = correctChoice != null;
            boolean hasUser = userChoice != null;
            boolean matched = hasKey && hasUser && correctChoice.equals(userChoice);
            boolean wrong = hasKey && hasUser && !correctChoice.equals(userChoice);

            MaterialCardView card = buildReviewCard(matched, wrong, hasKey && !hasUser, !hasKey && hasUser);

            LinearLayout container = new LinearLayout(this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));

            LinearLayout statementRow = new LinearLayout(this);
            statementRow.setOrientation(LinearLayout.HORIZONTAL);
            statementRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvLabel = new TextView(this);
            tvLabel.setText(row.label + ")");
            tvLabel.setTextSize(14);
            tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
            tvLabel.setTextColor(ContextCompat.getColor(this,
                    matched ? R.color.success : (wrong ? R.color.error : R.color.primary)));
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            labelLp.rightMargin = dpToPx(8);
            tvLabel.setLayoutParams(labelLp);

            View contentView = KaTeXHelper.createOptionContentView(
                    this, row.text, 14, ContextCompat.getColor(this, R.color.text_primary), null);

            statementRow.addView(tvLabel);
            statementRow.addView(contentView);
            container.addView(statementRow);
            maybeAddOptionImage(container, row.imageUrl);

            LinearLayout statusRow = new LinearLayout(this);
            statusRow.setOrientation(LinearLayout.HORIZONTAL);
            statusRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            statusLp.topMargin = dpToPx(8);
            statusRow.setLayoutParams(statusLp);

            String userText = hasUser ? (userChoice ? "Bạn chọn: Đúng" : "Bạn chọn: Sai") : "Bạn chọn: Chưa chọn";
            int userColor = matched ? R.color.success : (wrong ? R.color.error : R.color.text_secondary);
            statusRow.addView(buildChipBadge(userText, userColor));

            if (hasKey) {
                String keyText = correctChoice ? "Đáp án đúng: Đúng" : "Đáp án đúng: Sai";
                TextView tvKey = buildChipBadge(keyText, R.color.success);
                LinearLayout.LayoutParams keyLp = (LinearLayout.LayoutParams) tvKey.getLayoutParams();
                keyLp.leftMargin = dpToPx(12);
                tvKey.setLayoutParams(keyLp);
                statusRow.addView(tvKey);
            }

            container.addView(statusRow);
            card.addView(container);
            binding.llOptions.addView(card);
        }
    }

    private void renderMatchingReview(
            List<ReviewOptionRow> rows,
            List<String> legendLines,
            Map<String, Object> userPayload,
            QuestionAnswerKeyResponse answerKey
    ) {
        if (legendLines != null && !legendLines.isEmpty()) {
            MaterialCardView legendCard = new MaterialCardView(this);
            legendCard.setRadius(dpToPx(8));
            legendCard.setCardElevation(0);
            legendCard.setStrokeWidth(dpToPx(1));
            legendCard.setStrokeColor(ContextCompat.getColor(this, R.color.stroke_legend));
            legendCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface_legend));
            LinearLayout.LayoutParams legendLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            legendLp.bottomMargin = dpToPx(10);
            legendCard.setLayoutParams(legendLp);

            TextView tvLegend = new TextView(this);
            tvLegend.setText(TextUtils.join("\n", legendLines));
            tvLegend.setTextSize(13);
            tvLegend.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvLegend.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));
            legendCard.addView(tvLegend);
            binding.llOptions.addView(legendCard);
        }

        Map<String, String> correctMap = answerKey != null ? answerKey.getCorrectMatching() : new HashMap<>();

        for (int i = 0; i < rows.size(); i++) {
            ReviewOptionRow row = rows.get(i);
            String itemKey = String.valueOf(i + 1);
            String userVal = extractStringChoice(userPayload, itemKey, row.label);
            String correctVal = lookupString(correctMap, itemKey, row.label);

            boolean hasKey = correctVal != null && !correctVal.isEmpty();
            boolean hasUser = userVal != null && !userVal.isEmpty();
            boolean matched = hasKey && hasUser && correctVal.equalsIgnoreCase(userVal);
            boolean wrong = hasKey && hasUser && !correctVal.equalsIgnoreCase(userVal);

            MaterialCardView card = buildReviewCard(matched, wrong, hasKey && !hasUser, !hasKey && hasUser);

            LinearLayout container = new LinearLayout(this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));

            LinearLayout promptRow = new LinearLayout(this);
            promptRow.setOrientation(LinearLayout.HORIZONTAL);
            promptRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvLabel = new TextView(this);
            tvLabel.setText(itemKey + ".");
            tvLabel.setTextSize(14);
            tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
            tvLabel.setTextColor(ContextCompat.getColor(this,
                    matched ? R.color.success : (wrong ? R.color.error : R.color.primary)));
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            labelLp.rightMargin = dpToPx(8);
            tvLabel.setLayoutParams(labelLp);

            View contentView = KaTeXHelper.createOptionContentView(
                    this, row.text, 14, ContextCompat.getColor(this, R.color.text_primary), null);

            promptRow.addView(tvLabel);
            promptRow.addView(contentView);
            container.addView(promptRow);
            maybeAddOptionImage(container, row.imageUrl);

            LinearLayout statusRow = new LinearLayout(this);
            statusRow.setOrientation(LinearLayout.HORIZONTAL);
            statusRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            statusLp.topMargin = dpToPx(8);
            statusRow.setLayoutParams(statusLp);

            String userText = hasUser ? "Bạn ghép: " + userVal : "Bạn ghép: Chưa ghép";
            int userColor = matched ? R.color.success : (wrong ? R.color.error : R.color.text_secondary);
            statusRow.addView(buildChipBadge(userText, userColor));

            if (hasKey) {
                TextView tvKey = buildChipBadge("Đáp án đúng: " + correctVal, R.color.success);
                LinearLayout.LayoutParams keyLp = (LinearLayout.LayoutParams) tvKey.getLayoutParams();
                keyLp.leftMargin = dpToPx(12);
                tvKey.setLayoutParams(keyLp);
                statusRow.addView(tvKey);
            }

            container.addView(statusRow);
            card.addView(container);
            binding.llOptions.addView(card);
        }
    }

    private void renderShortAnswerReview(
            Map<String, Object> userPayload,
            QuestionAnswerKeyResponse answerKey
    ) {
        String userAnswer = extractShortAnswer(userPayload);
        String correctAnswer = answerKey != null ? answerKey.getCorrectShortAnswer() : null;

        boolean hasUser = userAnswer != null && !userAnswer.isEmpty();
        boolean hasKey = correctAnswer != null && !correctAnswer.trim().isEmpty();
        boolean matched = hasUser && hasKey && matchesShortAnswer(userAnswer, correctAnswer);
        boolean wrong = hasUser && hasKey && !matched;

        MaterialCardView card = buildReviewCard(matched, wrong, hasKey && !hasUser, !hasKey && hasUser);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14));

        TextView tvUserLabel = new TextView(this);
        tvUserLabel.setText("Đáp án của bạn:");
        tvUserLabel.setTextSize(12);
        tvUserLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        container.addView(tvUserLabel);

        TextView tvUserVal = new TextView(this);
        tvUserVal.setText(hasUser ? userAnswer : "Chưa trả lời");
        tvUserVal.setTextSize(16);
        tvUserVal.setTypeface(null, android.graphics.Typeface.BOLD);
        tvUserVal.setTextColor(ContextCompat.getColor(this,
                matched ? R.color.success : (wrong ? R.color.error : R.color.text_primary)));
        LinearLayout.LayoutParams userLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        userLp.topMargin = dpToPx(4);
        tvUserVal.setLayoutParams(userLp);
        container.addView(tvUserVal);

        if (hasKey) {
            View divider = new View(this);
            divider.setBackgroundColor(ContextCompat.getColor(this, R.color.divider));
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(1));
            divLp.topMargin = dpToPx(10);
            divLp.bottomMargin = dpToPx(10);
            divider.setLayoutParams(divLp);
            container.addView(divider);

            TextView tvCorrectLabel = new TextView(this);
            tvCorrectLabel.setText("Đáp án đúng:");
            tvCorrectLabel.setTextSize(12);
            tvCorrectLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            container.addView(tvCorrectLabel);

            TextView tvCorrectVal = new TextView(this);
            tvCorrectVal.setText(correctAnswer.trim());
            tvCorrectVal.setTextSize(16);
            tvCorrectVal.setTypeface(null, android.graphics.Typeface.BOLD);
            tvCorrectVal.setTextColor(ContextCompat.getColor(this, R.color.success));
            LinearLayout.LayoutParams corrLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            corrLp.topMargin = dpToPx(4);
            tvCorrectVal.setLayoutParams(corrLp);
            container.addView(tvCorrectVal);
        }

        card.addView(container);
        binding.llOptions.addView(card);
    }

    private void renderSingleChoiceReview(
            List<ReviewOptionRow> rows,
            Long selectedOptionId,
            QuestionAnswerKeyResponse answerKey
    ) {
        List<Long> correctOptionIds = answerKey != null
                ? answerKey.getCorrectOptionIds()
                : new ArrayList<>();
        boolean hasKey = !correctOptionIds.isEmpty();

        for (ReviewOptionRow row : rows) {
            boolean isThis = row.id != null && row.id.equals(selectedOptionId);
            boolean isCorrect = row.id != null && correctOptionIds.contains(row.id);

            MaterialCardView card = buildReviewCard(
                    isCorrect && isThis,
                    hasKey && isThis && !isCorrect,
                    isCorrect && !isThis,
                    !hasKey && isThis
            );

            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.HORIZONTAL);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));

            TextView tvLabel = new TextView(this);
            tvLabel.setText(row.label + ".");
            tvLabel.setTextSize(14);
            tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
            if (isCorrect) {
                tvLabel.setTextColor(ContextCompat.getColor(this, R.color.success));
            } else if (isThis) {
                tvLabel.setTextColor(ContextCompat.getColor(this, hasKey ? R.color.error : R.color.primary));
            } else {
                tvLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            }
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            labelLp.rightMargin = dpToPx(8);
            tvLabel.setLayoutParams(labelLp);

            View contentView = KaTeXHelper.createOptionContentView(
                    this, row.text, 14, ContextCompat.getColor(this, R.color.text_primary), null);

            inner.addView(tvLabel);
            inner.addView(wrapOptionContentWithImage(contentView, row.imageUrl));

            if (isCorrect && isThis) {
                inner.addView(buildStatusIcon("✓", R.color.success));
            } else if (isCorrect) {
                inner.addView(buildStatusLabel(getString(R.string.review_option_correct_label), R.color.success));
            } else if (isThis && hasKey) {
                LinearLayout statusCol = new LinearLayout(this);
                statusCol.setOrientation(LinearLayout.VERTICAL);
                statusCol.setGravity(Gravity.CENTER_HORIZONTAL);
                statusCol.addView(buildStatusIcon("✕", R.color.error));
                statusCol.addView(buildStatusLabel(getString(R.string.review_option_yours_label), R.color.error));
                inner.addView(statusCol);
            } else if (isThis) {
                inner.addView(buildStatusLabel(getString(R.string.review_option_yours_label), R.color.primary));
            }

            card.addView(inner);
            binding.llOptions.addView(card);
        }
    }

    private void maybeAddOptionImage(LinearLayout container, String imageUrl) {
        if (imageUrl == null || imageUrl.trim().isEmpty()) return;
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(dpToPx(160));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dpToPx(8);
        iv.setLayoutParams(lp);
        AvatarLoader.loadMediaImage(this, iv, imageUrl);
        container.addView(iv);
    }

    private View wrapOptionContentWithImage(View contentView, String imageUrl) {
        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            return contentView;
        }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        contentView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        col.addView(contentView);
        maybeAddOptionImage(col, imageUrl);
        return col;
    }

    private MaterialCardView buildReviewCard(
            boolean isMatchedCorrect,
            boolean isWrong,
            boolean isMissedCorrect,
            boolean isSelectedWithoutKey
    ) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dpToPx(10));
        card.setCardElevation(dpToPx(1));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dpToPx(10);
        card.setLayoutParams(cardLp);

        if (isMatchedCorrect || isMissedCorrect) {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.answer_correct));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.success));
            card.setStrokeWidth(dpToPx(2));
        } else if (isWrong) {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.answer_wrong));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.error));
            card.setStrokeWidth(dpToPx(2));
        } else if (isSelectedWithoutKey) {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.answer_selected));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.primary));
            card.setStrokeWidth(dpToPx(2));
        } else {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.stroke_default));
            card.setStrokeWidth(dpToPx(1));
        }
        return card;
    }

    private TextView buildChipBadge(String text, int colorRes) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(this, colorRes));
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    private TextView buildStatusIcon(String symbol, int colorRes) {
        TextView tv = new TextView(this);
        tv.setText(symbol);
        tv.setTextSize(18);
        tv.setTextColor(ContextCompat.getColor(this, colorRes));
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dpToPx(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView buildStatusLabel(String text, int colorRes) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11);
        tv.setTextColor(ContextCompat.getColor(this, colorRes));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dpToPx(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    static boolean matchesShortAnswer(String userAnswer, String correctAnswer) {
        if (userAnswer == null || correctAnswer == null) return false;
        String normUser = normalizeShortAnswer(userAnswer);
        if (normUser.isEmpty()) return false;
        String[] accepted = correctAnswer.split("[|;]");
        for (String candidate : accepted) {
            if (normUser.equals(normalizeShortAnswer(candidate))) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeShortAnswer(String raw) {
        if (raw == null) return "";
        return raw.trim().replace(',', '.').replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private String extractShortAnswer(Map<String, Object> payload) {
        if (payload == null) return null;
        Object val = payload.get("value");
        if (val == null) val = payload.get("text");
        if (val == null) val = payload.get("answer");
        if (val == null) return null;
        return String.valueOf(val).trim();
    }

    private Boolean extractBooleanChoice(Map<String, Object> payload, String keyLower, String rawLabel) {
        if (payload == null) return null;
        Object raw = payload.get(keyLower);
        if (raw == null && rawLabel != null) raw = payload.get(rawLabel);
        if (raw == null && rawLabel != null) raw = payload.get(rawLabel.toUpperCase(Locale.ROOT));
        if (raw instanceof Boolean) return (Boolean) raw;
        if (raw instanceof String) {
            String s = ((String) raw).trim().toLowerCase(Locale.ROOT);
            if ("true".equals(s) || "1".equals(s) || "đúng".equals(s)) return Boolean.TRUE;
            if ("false".equals(s) || "0".equals(s) || "sai".equals(s)) return Boolean.FALSE;
        }
        return null;
    }

    private Boolean lookupBoolean(Map<String, Boolean> map, String keyLower, String rawLabel) {
        if (map == null || map.isEmpty()) return null;
        if (map.containsKey(keyLower)) return map.get(keyLower);
        if (rawLabel != null && map.containsKey(rawLabel)) return map.get(rawLabel);
        if (rawLabel != null && map.containsKey(rawLabel.toUpperCase(Locale.ROOT))) {
            return map.get(rawLabel.toUpperCase(Locale.ROOT));
        }
        return null;
    }

    private String extractStringChoice(Map<String, Object> payload, String itemKey, String rawLabel) {
        if (payload == null) return null;
        Object raw = payload.get(itemKey);
        if (raw == null && rawLabel != null) raw = payload.get(rawLabel);
        return raw != null ? String.valueOf(raw).trim() : null;
    }

    private String lookupString(Map<String, String> map, String itemKey, String rawLabel) {
        if (map == null || map.isEmpty()) return null;
        if (map.containsKey(itemKey)) return map.get(itemKey);
        if (rawLabel != null && map.containsKey(rawLabel)) return map.get(rawLabel);
        return null;
    }

    private void navigate(int direction) {
        int next = currentIndex + direction;
        if (next >= 0 && next < questionIds.size()) {
            showQuestion(next);
        }
    }

    private void resetAiExplanationState() {
        binding.cardAiExplanation.setVisibility(View.GONE);
        KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation, "");
        binding.btnAiExplain.setEnabled(true);
        binding.btnAiHint.setEnabled(true);
        binding.btnAiTrap.setEnabled(true);
        binding.btnAiExplain.setText(R.string.review_ai_btn);
    }

    private void requestAiExplanation(String mode) {
        if (currentIndex < 0 || currentIndex >= questionIds.size()) return;
        if (!NetworkUtils.isOnline(this)) {
            binding.cardAiExplanation.setVisibility(View.VISIBLE);
            KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation,
                    getString(R.string.review_ai_offline));
            return;
        }
        Long questionId = questionIds.get(currentIndex);
        Long selectedOptionId = selectedAnswers.get(questionId);
        binding.cardAiExplanation.setVisibility(View.VISIBLE);
        KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation,
                getString(R.string.review_ai_loading));
        binding.btnAiExplain.setEnabled(false);
        binding.btnAiHint.setEnabled(false);
        binding.btnAiTrap.setEnabled(false);
        if ("EXPLAIN".equals(mode)) {
            binding.btnAiExplain.setText(R.string.review_ai_loading);
        }
        aiExplanationRepository.explain(questionId, selectedOptionId, mode, null, new AiExplanationRepository.ExplainCallback() {
            @Override
            public void onSuccess(AiExplainResponse response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (currentIndex < 0 || currentIndex >= questionIds.size()
                        || !questionId.equals(questionIds.get(currentIndex))) return;
                String aiText = response.getExplanation() != null && !response.getExplanation().trim().isEmpty()
                        ? response.getExplanation()
                        : getString(R.string.review_ai_empty);
                KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation, aiText);
                binding.btnAiExplain.setEnabled(true);
                binding.btnAiHint.setEnabled(true);
                binding.btnAiTrap.setEnabled(true);
                binding.btnAiExplain.setText(response.isCached()
                        ? R.string.review_ai_cached
                        : R.string.review_ai_btn);
            }

            @Override
            public void onError(String message) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (currentIndex < 0 || currentIndex >= questionIds.size()
                        || !questionId.equals(questionIds.get(currentIndex))) return;
                KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation, message);
                binding.btnAiExplain.setEnabled(true);
                binding.btnAiHint.setEnabled(true);
                binding.btnAiTrap.setEnabled(true);
                binding.btnAiExplain.setText(R.string.review_ai_retry);
            }
        });
    }

    private void showReportDialog() {
        if (currentIndex < 0 || currentIndex >= questionIds.size()) return;
        Long questionId = questionIds.get(currentIndex);
        EditText input = new EditText(this);
        input.setHint(R.string.review_report_hint);
        input.setMinLines(3);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        int pad = dpToPx(16);
        input.setPadding(pad, dpToPx(8), pad, 0);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.review_report_title)
                .setView(input)
                .setPositiveButton(R.string.review_report_send, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String message = input.getText().toString().trim();
            if (message.isEmpty()) {
                input.setError(getString(R.string.review_report_empty_error));
                return;
            }
            submitReport(questionId, message, dialog);
        }));
        dialog.show();
    }

    private void submitReport(Long questionId, String message, AlertDialog dialog) {
        binding.btnReportQuestion.setEnabled(false);
        ticketRepository.createTicket(questionId, message, new TicketRepository.TicketCallback() {
            @Override
            public void onSuccess(com.example.v_sat_compass.data.model.Ticket ticket) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                binding.btnReportQuestion.setEnabled(true);
                if (dialog.isShowing()) dialog.dismiss();
                Toast.makeText(ExamReviewActivity.this, R.string.review_report_success, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                binding.btnReportQuestion.setEnabled(true);
                Toast.makeText(ExamReviewActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private Set<Long> computeAnsweredQuestionIds() {
        Set<Long> set = new HashSet<>();
        for (Map.Entry<Long, Long> entry : selectedAnswers.entrySet()) {
            if (entry.getValue() != null) set.add(entry.getKey());
        }
        for (Map.Entry<Long, Map<String, Object>> entry : answerPayloads.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                set.add(entry.getKey());
            }
        }
        return set;
    }

    @SuppressLint("SetTextI18n")
    private void showQuestionGridDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_question_grid, null);

        Set<Long> answeredIds = computeAnsweredQuestionIds();
        int answeredCount = 0;
        for (Long qId : questionIds) {
            if (answeredIds.contains(qId)) answeredCount++;
        }

        TextView tvAnswered = dialogView.findViewById(R.id.tvAnsweredCount);
        TextView tvBookmarked = dialogView.findViewById(R.id.tvBookmarkedCount);
        tvAnswered.setText(getString(R.string.review_grid_answered, answeredCount, questionIds.size()));
        tvBookmarked.setText(getString(R.string.review_grid_skipped, questionIds.size() - answeredCount));

        RecyclerView rvGrid = dialogView.findViewById(R.id.rvQuestionGrid);
        rvGrid.setLayoutManager(new GridLayoutManager(this, 7));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .create();

        ReviewGridAdapter adapter = new ReviewGridAdapter(
                questionIds, selectedAnswers, answeredIds, currentIndex,
                position -> {
                    dialog.dismiss();
                    showQuestion(position);
                });
        rvGrid.setAdapter(adapter);

        View btnSubmit = dialogView.findViewById(R.id.btnSubmitFromGrid);
        if (btnSubmit != null) btnSubmit.setVisibility(View.GONE);

        dialog.show();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_CURRENT_INDEX, currentIndex);
    }

    @Override
    protected void onPause() {
        super.onPause();
        releaseReviewMediaPlayer();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        releaseReviewMediaPlayer();
        if (offlineExamRepository != null) {
            offlineExamRepository.clearDecryptedAudioCache(this, examId);
        }
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }
}
