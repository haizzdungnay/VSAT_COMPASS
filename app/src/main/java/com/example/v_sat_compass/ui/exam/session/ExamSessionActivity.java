package com.example.v_sat_compass.ui.exam.session;

import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.ExamApi;
import com.example.v_sat_compass.data.local.LocalExamDataSource;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.ClientSubmitRequest;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.ExamHistoryEntry;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.data.model.proctoring.ProctoringViolationType;
import com.example.v_sat_compass.data.model.session.AudioPlayResponse;
import com.example.v_sat_compass.data.model.session.QuestionOptionContentResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.data.repository.GamificationRepository;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.data.repository.OfflineExamSyncRepository;
import com.example.v_sat_compass.data.repository.SessionContentRepository;
import com.example.v_sat_compass.databinding.ActivityExamSessionBinding;
import com.example.v_sat_compass.util.AudioPlayLimiter;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.ProctoringMonitor;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UserRoleHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.ResponseBody;
import org.json.JSONObject;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ExamSessionActivity extends AppCompatActivity {
    private static final String BACKEND_REVIEW_PREFS = "vsat_backend_review";
    private static final String PREF_SESSION_PREFIX = "session_id_";
    private static final String PREF_QUESTION_IDS_PREFIX = "question_ids_";
    private static final String PREF_QUESTIONS_PREFIX = "questions_";
    private static final String PREF_ANSWER_PAYLOADS_PREFIX = "answer_payloads_";

    private static final String STATE_REMAINING_TIME_MS = "state_remaining_time_ms";
    private static final String STATE_SESSION_START_MS = "state_session_start_ms";
    private static final String STATE_CURRENT_INDEX = "state_current_index";
    private static final String STATE_SESSION_ID = "state_session_id";
    private static final String STATE_HAS_REMOTE_SESSION = "state_has_remote_session";
    private static final String STATE_OFFLINE_DOWNLOADED = "state_offline_downloaded";
    private static final String STATE_VARIANT_CODE = "state_variant_code";
    private static final String STATE_TOTAL_QUESTIONS = "state_total_questions";
    private static final String STATE_QUESTION_IDS_JSON = "state_question_ids_json";
    private static final String STATE_SELECTED_ANSWERS_JSON = "state_selected_answers_json";
    private static final String STATE_SHORT_ANSWERS_JSON = "state_short_answers_json";
    private static final String STATE_TF_ANSWERS_JSON = "state_tf_answers_json";
    private static final String STATE_MATCHING_ANSWERS_JSON = "state_matching_answers_json";
    private static final String STATE_BOOKMARKS_JSON = "state_bookmarks_json";
    private static final String STATE_QUESTION_TIMES_JSON = "state_question_times_json";

    /**
     * Build a per-user pref key so cached backend session/question snapshots
     * never leak across accounts on the same device (admin vs student).
     */
    private static String perUserKey(String prefix, long examId) {
        long userId = UserRoleHelper.getUserId();
        return prefix + userId + "_" + examId;
    }

    private ActivityExamSessionBinding binding;
    private ExamApi examApi;
    private SessionContentRepository sessionContentRepository;
    private OfflineExamRepository offlineExamRepository;
    private ProctoringMonitor proctoringMonitor;

    private Long sessionId;
    private long examId;
    private String examTitle;
    private String examSubject;
    private String variantCode;
    private int durationMinutes;
    private int totalQuestions;

    private List<Long> questionIds = new ArrayList<>();
    private int currentIndex = 0;
    private Question currentQuestion;
    private SessionQuestionContentResponse currentBackendQuestion;
    private Map<Long, Long> selectedAnswers = new HashMap<>();
    private final Map<Long, String> shortAnswers = new HashMap<>();
    private final Map<Long, Map<String, Boolean>> trueFalseAnswers = new HashMap<>();
    private final Map<Long, Map<String, String>> matchingAnswers = new HashMap<>();
    private Set<Long> bookmarkedQuestions = new HashSet<>();
    // Cache questions fetched from API so we can score locally without extra requests
    private Map<Long, Question> questionCache = new HashMap<>();
    private Map<Long, SessionQuestionContentResponse> backendQuestionCache = new HashMap<>();
    private boolean offlineDownloadedSession;
    private int offlineQuestionLoadGeneration;

    private CountDownTimer timer;
    private long sessionStartMillis;
    private long remainingTimeMillis = -1L;
    private final Map<Long, Integer> questionTimeSpentSeconds = new HashMap<>();
    private Long activeQuestionId;
    private long activeQuestionEnteredAtMillis;
    private AudioPlayLimiter audioPlayLimiter;
    private MediaPlayer audioPlayer;
    private Long currentAudioGroupId = null;
    private boolean isAudioPlaying = false;
    private boolean isAudioPaused = false;
    private boolean audioRequestInFlight = false;
    private boolean lockTaskStarted = false;
    private long lockTaskStartTimestamp = 0L;
    private boolean sessionSubmitted = false;
    private boolean submissionInProgress = false;

    private static final long SHORT_ANSWER_DEBOUNCE_MS = 500L;
    private final Handler shortAnswerDebounceHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingShortAnswerSyncRunnable;
    private final ShortAnswerSyncHelper shortAnswerSyncHelper = new ShortAnswerSyncHelper();

    // Colors for option cards
    private int colorDefault;
    private int colorSelected;
    private int strokeDefault;
    private int strokeSelected;
    private final boolean clientSideProcessing = ApiClient.isClientSideExamProcessingEnabled();
    private final boolean backendExamContent = ApiClient.USE_BACKEND_EXAM_CONTENT;
    private boolean hasRemoteSession;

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

        examApi = ApiClient.getClient().create(ExamApi.class);
        sessionContentRepository = new SessionContentRepository();
        offlineExamRepository = OfflineExamRepository.getInstance();
        audioPlayLimiter = new AudioPlayLimiter();

        colorDefault = ContextCompat.getColor(this, R.color.card_background);
        colorSelected = ContextCompat.getColor(this, R.color.answer_selected);
        strokeDefault = ContextCompat.getColor(this, R.color.stroke_default);
        strokeSelected = ContextCompat.getColor(this, R.color.primary);

        examId = getIntent().getLongExtra("exam_id", 0);
        examTitle = getIntent().getStringExtra("exam_title");
        examSubject = getIntent().getStringExtra("exam_subject");
        durationMinutes = getIntent().getIntExtra("duration_minutes", 60);
        totalQuestions = getIntent().getIntExtra("total_questions", 0);

        String examMode = getIntent().getStringExtra("exam_mode");
        boolean isScheduledMock = "SCHEDULED_MOCK".equalsIgnoreCase(examMode)
                || (examTitle != null && examTitle.toUpperCase(Locale.ROOT).contains("SCHEDULED_MOCK"));
        proctoringMonitor = new ProctoringMonitor(isScheduledMock);
        if ((isScheduledMock || !com.example.v_sat_compass.BuildConfig.DEBUG) && getWindow() != null) {
            getWindow().setFlags(
                    android.view.WindowManager.LayoutParams.FLAG_SECURE,
                    android.view.WindowManager.LayoutParams.FLAG_SECURE
            );
        }

        String displayTitle = examTitle != null ? examTitle : "Đề thi";
        binding.tvExamTitle.setText(displayTitle);
        updateSyncStatus(false);

        binding.btnBack.setOnClickListener(v -> confirmExit());
        binding.btnPrevious.setOnClickListener(v -> navigateQuestion(-1));
        binding.btnNext.setOnClickListener(v -> navigateQuestion(1));
        binding.btnGrid.setOnClickListener(v -> showQuestionGrid());
        binding.btnBookmarkContainer.setOnClickListener(v -> toggleBookmark());

        if (savedInstanceState != null && restoreSessionState(savedInstanceState)) {
            updateSyncStatus(hasRemoteSession);
            if (hasRemoteSession && sessionId != null) {
                syncAudioPlayCountsFromServer();
            }
            loadQuestion(currentIndex);
            startTimer(remainingTimeMillis > 0L ? remainingTimeMillis : durationMinutes * 60 * 1000L);
        } else {
            startSession();
        }
    }

    private boolean restoreSessionState(Bundle state) {
        Gson gson = new Gson();
        String qIdsJson = state.getString(STATE_QUESTION_IDS_JSON);
        if (qIdsJson == null || qIdsJson.isEmpty()) return false;
        try {
            Type longListType = new TypeToken<ArrayList<Long>>() {}.getType();
            List<Long> restoredIds = gson.fromJson(qIdsJson, longListType);
            if (restoredIds == null || restoredIds.isEmpty()) return false;
            questionIds.clear();
            questionIds.addAll(restoredIds);

            remainingTimeMillis = state.getLong(STATE_REMAINING_TIME_MS, durationMinutes * 60 * 1000L);
            sessionStartMillis = state.getLong(STATE_SESSION_START_MS, System.currentTimeMillis());
            currentIndex = Math.max(0, Math.min(questionIds.size() - 1, state.getInt(STATE_CURRENT_INDEX, 0)));
            long restoredSessionId = state.getLong(STATE_SESSION_ID, -1L);
            sessionId = restoredSessionId > 0L ? restoredSessionId : null;
            hasRemoteSession = state.getBoolean(STATE_HAS_REMOTE_SESSION, false);
            offlineDownloadedSession = state.getBoolean(STATE_OFFLINE_DOWNLOADED, false);
            variantCode = state.getString(STATE_VARIANT_CODE);
            totalQuestions = state.getInt(STATE_TOTAL_QUESTIONS, questionIds.size());

            String selJson = state.getString(STATE_SELECTED_ANSWERS_JSON);
            if (selJson != null) {
                Map<Long, Long> map = gson.fromJson(selJson, new TypeToken<HashMap<Long, Long>>() {}.getType());
                if (map != null) selectedAnswers.putAll(map);
            }
            String shortJson = state.getString(STATE_SHORT_ANSWERS_JSON);
            if (shortJson != null) {
                Map<Long, String> map = gson.fromJson(shortJson, new TypeToken<HashMap<Long, String>>() {}.getType());
                if (map != null) shortAnswers.putAll(map);
            }
            shortAnswerSyncHelper.sanitizeRestoredState(shortAnswers, selectedAnswers);
            String tfJson = state.getString(STATE_TF_ANSWERS_JSON);
            if (tfJson != null) {
                Map<Long, Map<String, Boolean>> map = gson.fromJson(
                        tfJson, new TypeToken<HashMap<Long, HashMap<String, Boolean>>>() {}.getType());
                if (map != null) trueFalseAnswers.putAll(map);
            }
            String matchJson = state.getString(STATE_MATCHING_ANSWERS_JSON);
            if (matchJson != null) {
                Map<Long, Map<String, String>> map = gson.fromJson(
                        matchJson, new TypeToken<HashMap<Long, HashMap<String, String>>>() {}.getType());
                if (map != null) matchingAnswers.putAll(map);
            }
            String bmJson = state.getString(STATE_BOOKMARKS_JSON);
            if (bmJson != null) {
                Set<Long> set = gson.fromJson(bmJson, new TypeToken<HashSet<Long>>() {}.getType());
                if (set != null) bookmarkedQuestions.addAll(set);
            }
            String timesJson = state.getString(STATE_QUESTION_TIMES_JSON);
            if (timesJson != null) {
                Map<Long, Integer> map = gson.fromJson(timesJson, new TypeToken<HashMap<Long, Integer>>() {}.getType());
                if (map != null) questionTimeSpentSeconds.putAll(map);
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        flushAllDirtyShortAnswers();
        flushActiveQuestionTime();
        Gson gson = new Gson();
        outState.putLong(STATE_REMAINING_TIME_MS, remainingTimeMillis);
        outState.putLong(STATE_SESSION_START_MS, sessionStartMillis);
        outState.putInt(STATE_CURRENT_INDEX, currentIndex);
        outState.putLong(STATE_SESSION_ID, sessionId != null ? sessionId : -1L);
        outState.putBoolean(STATE_HAS_REMOTE_SESSION, hasRemoteSession);
        outState.putBoolean(STATE_OFFLINE_DOWNLOADED, offlineDownloadedSession);
        outState.putString(STATE_VARIANT_CODE, variantCode);
        outState.putInt(STATE_TOTAL_QUESTIONS, totalQuestions);
        outState.putString(STATE_QUESTION_IDS_JSON, gson.toJson(questionIds));
        outState.putString(STATE_SELECTED_ANSWERS_JSON, gson.toJson(selectedAnswers));
        outState.putString(STATE_SHORT_ANSWERS_JSON, gson.toJson(shortAnswers));
        outState.putString(STATE_TF_ANSWERS_JSON, gson.toJson(trueFalseAnswers));
        outState.putString(STATE_MATCHING_ANSWERS_JSON, gson.toJson(matchingAnswers));
        outState.putString(STATE_BOOKMARKS_JSON, gson.toJson(bookmarkedQuestions));
        outState.putString(STATE_QUESTION_TIMES_JSON, gson.toJson(questionTimeSpentSeconds));
    }

    private void startSession() {
        sessionStartMillis = System.currentTimeMillis();

        if (offlineExamRepository.isDownloaded(this, examId)) {
            startOfflineDownloadedSession();
            return;
        }

        if (backendExamContent) {
            startBackendContentSession();
            return;
        }

        if (clientSideProcessing) {
            startLocalSession();
            tryBootstrapRemoteSession();
            return;
        }

        Map<String, Long> body = new HashMap<>();
        body.put("examId", examId);

        examApi.startSession(body).enqueue(new Callback<ApiResponse<ExamSession>>() {
            @Override
            public void onResponse(Call<ApiResponse<ExamSession>> call, Response<ApiResponse<ExamSession>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    ExamSession session = response.body().getData();
                    sessionId = session.getId();
                    variantCode = session.getVariantCode();
                    hasRemoteSession = true;
                    updateSyncStatus(true);
                    syncAudioPlayCountsFromServer();
                    questionIds.clear();
                    questionIds.addAll(session.getOrderedQuestionIds());
                    if (questionIds.isEmpty()) {
                        loadExamDetailFromLocal();
                        return;
                    }
                    totalQuestions = questionIds.size();
                    loadQuestion(0);
                    startTimer();
                } else {
                    String errMsg = extractApiErrorMessage(response, "Không thể bắt đầu bài thi");
                    Toast.makeText(ExamSessionActivity.this, errMsg, Toast.LENGTH_LONG).show();
                    finish();
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<ExamSession>> call, Throwable t) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                startLocalSession();
            }
        });
    }

    private void startBackendContentSession() {
        Map<String, Long> body = new HashMap<>();
        body.put("examId", examId);

        examApi.startSession(body).enqueue(new Callback<ApiResponse<ExamSession>>() {
            @Override
            public void onResponse(Call<ApiResponse<ExamSession>> call,
                                   Response<ApiResponse<ExamSession>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    ExamSession session = response.body().getData();
                    sessionId = session.getId();
                    variantCode = session.getVariantCode();
                    hasRemoteSession = true;
                    updateSyncStatus(true);
                    syncAudioPlayCountsFromServer();
                    questionIds.clear();
                    // Backend v0.10.2 returns orderedQuestionIds for content fetch order.
                    questionIds.addAll(session.getOrderedQuestionIds());
                    totalQuestions = questionIds.size();
                    android.util.Log.d("ExamSession",
                            "startBackendContentSession OK sessionId=" + sessionId
                                    + " questionIds=" + questionIds);
                    if (questionIds.isEmpty()) {
                        showEmptyExamAndExit("Đề thi này hiện chưa có câu hỏi nào.");
                        return;
                    }
                    loadQuestion(0);
                    startTimer();
                } else {
                    String fallback = response.code() == 403
                            ? "Đề thi này yêu cầu mở khóa trước khi làm bài"
                            : getString(R.string.exam_start_backend_error);
                    String errMsg = extractApiErrorMessage(response, fallback);
                    android.util.Log.w("ExamSession",
                            "startBackendContentSession failed code=" + response.code()
                                    + " errMsg=" + errMsg);
                    Toast.makeText(ExamSessionActivity.this, errMsg, Toast.LENGTH_LONG).show();
                    finish();
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<ExamSession>> call, Throwable t) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                Toast.makeText(ExamSessionActivity.this,
                        getString(R.string.exam_start_backend_error), Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private void startLocalSession() {
        hasRemoteSession = false;
        sessionId = System.currentTimeMillis();
        updateSyncStatus(false);
        loadExamDetailFromLocal();
        startTimer();
    }

    private void startOfflineDownloadedSession() {
        offlineDownloadedSession = true;
        hasRemoteSession = false;
        sessionId = System.currentTimeMillis();
        updateSyncStatus(false);
        loadExamDetailFromDownloadedAsync(true);
    }

    private void tryBootstrapRemoteSession() {
        Map<String, Long> body = new HashMap<>();
        body.put("examId", examId);

        examApi.startSession(body).enqueue(new Callback<ApiResponse<ExamSession>>() {
            @Override
            public void onResponse(Call<ApiResponse<ExamSession>> call, Response<ApiResponse<ExamSession>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    ExamSession remoteSession = response.body().getData();
                    if (remoteSession != null && remoteSession.getId() != null) {
                        sessionId = remoteSession.getId();
                        variantCode = remoteSession.getVariantCode();
                        hasRemoteSession = true;
                        updateSyncStatus(true);
                    }
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<ExamSession>> call, Throwable t) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                // Keep local-only exam flow when backend is unavailable.
                updateSyncStatus(false);
            }
        });
    }

    private void updateSyncStatus(boolean onlineSyncEnabled) {
        if (onlineSyncEnabled) {
            String statusText = (variantCode != null && !variantCode.trim().isEmpty())
                    ? getString(R.string.sync_status_online_variant, variantCode.trim())
                    : getString(R.string.sync_status_online);
            binding.tvSyncStatus.setText(statusText);
            binding.tvSyncStatus.setTextColor(ContextCompat.getColor(this, R.color.primary));
        } else {
            binding.tvSyncStatus.setText(R.string.sync_status_offline);
            binding.tvSyncStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void syncAudioPlayCountsFromServer() {
        if (!hasRemoteSession || sessionId == null || offlineDownloadedSession) return;
        examApi.getAudioPlayCounts(sessionId).enqueue(new Callback<ApiResponse<Map<String, Integer>>>() {
            @Override
            public void onResponse(Call<ApiResponse<Map<String, Integer>>> call,
                                   Response<ApiResponse<Map<String, Integer>>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    Map<String, Integer> counts = response.body().getData();
                    for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                        String key = entry.getKey();
                        Integer count = entry.getValue();
                        if (key != null && key.startsWith("g:") && count != null) {
                            try {
                                long gId = Long.parseLong(key.substring(2));
                                audioPlayLimiter.setPlayCount(gId, count);
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                    if (currentAudioGroupId != null) {
                        QuestionGroup activeGroup = currentBackendQuestion != null
                                ? currentBackendQuestion.getQuestionGroup()
                                : (currentQuestion != null ? currentQuestion.getQuestionGroup() : null);
                        if (activeGroup != null) {
                            updateAudioPlayerUI(currentAudioGroupId, activeGroup);
                        }
                    }
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Map<String, Integer>>> call, Throwable t) {
                // Keep local counts on transient failure
            }
        });
    }

    private void flushActiveQuestionTime() {
        if (activeQuestionId != null && activeQuestionEnteredAtMillis > 0L) {
            long deltaMs = System.currentTimeMillis() - activeQuestionEnteredAtMillis;
            if (deltaMs >= 1000L) {
                int deltaSec = (int) (deltaMs / 1000L);
                int prev = questionTimeSpentSeconds.getOrDefault(activeQuestionId, 0);
                questionTimeSpentSeconds.put(activeQuestionId, prev + deltaSec);
                activeQuestionEnteredAtMillis = System.currentTimeMillis();
            }
        }
    }

    private void enterQuestionTimer(Long questionId) {
        flushActiveQuestionTime();
        activeQuestionId = questionId;
        activeQuestionEnteredAtMillis = System.currentTimeMillis();
    }

    private void loadExamDetailFromLocal() {
        if (offlineDownloadedSession) {
            loadExamDetailFromDownloadedAsync(false);
            return;
        }
        Exam exam = LocalExamDataSource.getInstance().getExamDetail(this, examId);
        if (exam == null || exam.getQuestions() == null || exam.getQuestions().isEmpty()) {
            showEmptyExamAndExit("Không có dữ liệu đề thi cục bộ");
            return;
        }

        questionIds.clear();
        for (Exam.ExamQuestion q : exam.getQuestions()) {
            questionIds.add(q.getQuestionId());
        }
        if (questionIds.isEmpty()) {
            showEmptyExamAndExit("Đề thi này hiện chưa có câu hỏi nào.");
            return;
        }
        totalQuestions = questionIds.size();
        loadQuestion(0);
    }

    private void loadExamDetailFromDownloadedAsync(boolean startTimerAfterLoad) {
        binding.tvQuestionText.setText(R.string.exam_loading_offline);
        binding.llOptions.removeAllViews();
        offlineExamRepository.loadQuestionIds(this, examId, downloadedQuestionIds -> {
            if (binding == null || isFinishing() || isDestroyed()) return;
            if (downloadedQuestionIds == null || downloadedQuestionIds.isEmpty()) {
                showEmptyExamAndExit(getString(R.string.exam_empty_offline));
                return;
            }
            questionIds.clear();
            questionIds.addAll(downloadedQuestionIds);
            totalQuestions = questionIds.size();
            loadQuestion(0);
            if (startTimerAfterLoad) {
                startTimer();
            }
        });
    }

    private void loadQuestion(int index) {
        // Defensive guard: never divide by zero or index out of an empty list.
        if (questionIds == null || questionIds.isEmpty() || totalQuestions <= 0) {
            showEmptyExamAndExit("Đề thi này hiện chưa có câu hỏi nào.");
            return;
        }
        if (index < 0 || index >= questionIds.size()) return;

        currentIndex = index;
        Long questionId = questionIds.get(index);
        enterQuestionTimer(questionId);

        binding.tvQuestionNumber.setText("Câu " + (index + 1) + "/" + totalQuestions);
        int progressPercent = (int) (((index + 1) * 100.0) / totalQuestions);
        binding.progressQuestion.setProgress(progressPercent);

        binding.btnPrevious.setEnabled(index > 0);
        binding.btnNext.setText(index == totalQuestions - 1 ? "Nộp bài" : "Tiếp theo");

        if (backendExamContent && hasRemoteSession) {
            loadBackendQuestion(questionId);
            return;
        }

        // Serve from cache first to avoid redundant network calls
        if (questionCache.containsKey(questionId)) {
            currentQuestion = questionCache.get(questionId);
            displayQuestion(currentQuestion);
            updateBookmarkIcon();
            return;
        }

        if (clientSideProcessing || !hasRemoteSession) {
            if (offlineDownloadedSession) {
                loadDownloadedQuestionAsync(index, questionId);
                return;
            }
            Question localQuestion = LocalExamDataSource.getInstance().getQuestion(this, questionId);
            if (localQuestion != null) {
                currentQuestion = localQuestion;
                questionCache.put(questionId, localQuestion);
                displayQuestion(currentQuestion);
                updateBookmarkIcon();
            } else {
                Toast.makeText(this, "Không tìm thấy câu hỏi cục bộ", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        final int expectedIndex = index;
        examApi.getSessionQuestion(sessionId, questionId).enqueue(new Callback<ApiResponse<Question>>() {
            @Override
            public void onResponse(Call<ApiResponse<Question>> call, Response<ApiResponse<Question>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    Question loaded = response.body().getData();
                    if (loaded != null) {
                        questionCache.put(questionId, loaded); // cache for scoring
                    }
                    if (currentIndex != expectedIndex) return;
                    currentQuestion = loaded;
                    displayQuestion(currentQuestion);
                    updateBookmarkIcon();
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Question>> call, Throwable t) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (currentIndex != expectedIndex) return;
                Question localQuestion = LocalExamDataSource.getInstance().getQuestion(ExamSessionActivity.this, questionId);
                if (localQuestion != null) {
                    currentQuestion = localQuestion;
                    questionCache.put(questionId, localQuestion);
                    displayQuestion(currentQuestion);
                    updateBookmarkIcon();
                } else {
                    Toast.makeText(ExamSessionActivity.this, "Lỗi tải câu hỏi", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void loadDownloadedQuestionAsync(int requestedIndex, Long questionId) {
        int generation = ++offlineQuestionLoadGeneration;
        currentQuestion = null;
        binding.tvQuestionText.setText(R.string.exam_loading_question_offline);
        binding.llOptions.removeAllViews();
        offlineExamRepository.loadQuestion(this, examId, questionId, localQuestion -> {
            if (binding == null || generation != offlineQuestionLoadGeneration
                    || requestedIndex != currentIndex || questionIds == null
                    || currentIndex < 0 || currentIndex >= questionIds.size()
                    || !questionId.equals(questionIds.get(currentIndex))) {
                return;
            }
            if (localQuestion != null) {
                currentQuestion = localQuestion;
                questionCache.put(questionId, localQuestion);
                displayQuestion(currentQuestion);
                updateBookmarkIcon();
            } else {
                Toast.makeText(this, R.string.exam_not_found_question_offline, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /**
     * Show a clear error dialog when the exam has no questions, then close the activity.
     * Prevents the black-screen divide-by-zero crash and guides the user back to the
     * previous screen.
     */
    private void showEmptyExamAndExit(String message) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
        new AlertDialog.Builder(this)
                .setTitle("Không thể mở đề thi")
                .setMessage(message != null ? message : "Đề thi này hiện chưa có câu hỏi nào.")
                .setCancelable(false)
                .setPositiveButton("Quay lại", (d, w) -> finish())
                .show();
    }

    private void loadBackendQuestion(Long questionId) {
        currentQuestion = null;
        if (sessionId == null) {
            Toast.makeText(this, R.string.exam_no_backend_session, Toast.LENGTH_SHORT).show();
            binding.tvQuestionText.setText(R.string.exam_no_backend_session);
            return;
        }

        if (backendQuestionCache.containsKey(questionId)) {
            currentBackendQuestion = backendQuestionCache.get(questionId);
            displayBackendQuestion(currentBackendQuestion);
            updateBookmarkIcon();
            return;
        }

        android.util.Log.d("ExamSession",
                "loadBackendQuestion sessionId=" + sessionId + " questionId=" + questionId);
        final int expectedIndex = currentIndex;
        sessionContentRepository.getQuestion(sessionId, questionId,
                new SessionContentRepository.RepositoryCallback<SessionQuestionContentResponse>() {
                    @Override
                    public void onSuccess(SessionQuestionContentResponse data) {
                        if (data != null) {
                            backendQuestionCache.put(questionId, data);
                        }
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (currentIndex != expectedIndex || currentIndex < 0
                                || currentIndex >= questionIds.size()
                                || !questionId.equals(questionIds.get(currentIndex))) {
                            return;
                        }
                        currentBackendQuestion = data;
                        displayBackendQuestion(data);
                        updateBookmarkIcon();
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (currentIndex != expectedIndex) return;
                        String message = error != null && error.getMessage() != null
                                ? error.getMessage()
                                : getString(R.string.exam_load_question_error);
                        android.util.Log.w("ExamSession",
                                "loadBackendQuestion failed q=" + questionId
                                        + " status=" + (error != null ? error.getStatusCode() : -1)
                                        + " code=" + (error != null ? error.getCode() : null)
                                        + " msg=" + message);
                        Toast.makeText(ExamSessionActivity.this, message, Toast.LENGTH_SHORT).show();
                        binding.tvQuestionText.setText("Lỗi tải câu hỏi: " + message);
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

    private void renderTrueFalseWidget(Long questionId, List<Question.Option> opts) {
        binding.llOptions.addView(createFormatBadge(
                "PHẦN 1: CÂU HỎI ĐÚNG / SAI (4 Ý)", R.color.badge_tf_text, R.color.badge_tf_bg));

        Map<String, Boolean> currentTf = trueFalseAnswers.computeIfAbsent(questionId, k -> new HashMap<>());
        if (opts == null || opts.isEmpty()) return;

        for (int i = 0; i < opts.size(); i++) {
            Question.Option opt = opts.get(i);
            String label = opt.getOptionLabel() != null ? opt.getOptionLabel() : String.valueOf((char) ('a' + i));
            String propKey = label.toLowerCase(Locale.ROOT);
            Boolean currentVal = currentTf.get(propKey);

            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(dpToPx(8));
            card.setCardElevation(dpToPx(1));
            card.setStrokeWidth(dpToPx(1));
            card.setStrokeColor(strokeDefault);
            card.setCardBackgroundColor(colorDefault);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dpToPx(8);
            card.setLayoutParams(cardLp);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));

            String stmtText = label + ") " + (opt.getOptionText() != null ? opt.getOptionText() : "");
            View contentView = KaTeXHelper.createOptionContentView(
                    this, stmtText, 13, ContextCompat.getColor(this, R.color.text_primary), null);
            row.addView(contentView);

            TextView btnDung = new TextView(this);
            btnDung.setText("Đúng");
            btnDung.setTextSize(12);
            btnDung.setGravity(Gravity.CENTER);
            btnDung.setTypeface(null, android.graphics.Typeface.BOLD);
            boolean isDung = Boolean.TRUE.equals(currentVal);
            btnDung.setTextColor(ContextCompat.getColor(this, isDung ? R.color.white : R.color.success));
            android.graphics.drawable.GradientDrawable gdDung = new android.graphics.drawable.GradientDrawable();
            gdDung.setColor(ContextCompat.getColor(this, isDung ? R.color.success : R.color.answer_correct));
            gdDung.setCornerRadius(dpToPx(6));
            btnDung.setBackground(gdDung);
            btnDung.setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6));
            LinearLayout.LayoutParams dungLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dungLp.leftMargin = dpToPx(6);
            dungLp.rightMargin = dpToPx(6);
            btnDung.setLayoutParams(dungLp);
            Long optId = opt.getId();
            btnDung.setOnClickListener(v -> {
                currentTf.put(propKey, true);
                selectedAnswers.put(questionId, optId);
                submitAnswer(questionId, optId, new HashMap<>(currentTf));
                displayQuestion(currentQuestion);
            });
            row.addView(btnDung);

            TextView btnSai = new TextView(this);
            btnSai.setText("Sai");
            btnSai.setTextSize(12);
            btnSai.setGravity(Gravity.CENTER);
            btnSai.setTypeface(null, android.graphics.Typeface.BOLD);
            boolean isSai = Boolean.FALSE.equals(currentVal);
            btnSai.setTextColor(ContextCompat.getColor(this, isSai ? R.color.white : R.color.error));
            android.graphics.drawable.GradientDrawable gdSai = new android.graphics.drawable.GradientDrawable();
            gdSai.setColor(ContextCompat.getColor(this, isSai ? R.color.error : R.color.answer_wrong));
            gdSai.setCornerRadius(dpToPx(6));
            btnSai.setBackground(gdSai);
            btnSai.setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6));
            btnSai.setOnClickListener(v -> {
                currentTf.put(propKey, false);
                selectedAnswers.put(questionId, optId);
                submitAnswer(questionId, optId, new HashMap<>(currentTf));
                displayQuestion(currentQuestion);
            });
            row.addView(btnSai);

            card.addView(row);
            binding.llOptions.addView(card);
        }
    }

    private void renderBackendTrueFalseWidget(Long questionId, List<QuestionOptionContentResponse> opts) {
        binding.llOptions.addView(createFormatBadge(
                "PHẦN 1: CÂU HỎI ĐÚNG / SAI (4 Ý)", R.color.badge_tf_text, R.color.badge_tf_bg));

        Map<String, Boolean> currentTf = trueFalseAnswers.computeIfAbsent(questionId, k -> new HashMap<>());
        if (opts == null || opts.isEmpty()) return;

        for (int i = 0; i < opts.size(); i++) {
            QuestionOptionContentResponse opt = opts.get(i);
            String label = String.valueOf((char) ('a' + i));
            String propKey = label.toLowerCase(Locale.ROOT);
            Boolean currentVal = currentTf.get(propKey);

            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(dpToPx(8));
            card.setCardElevation(dpToPx(1));
            card.setStrokeWidth(dpToPx(1));
            card.setStrokeColor(strokeDefault);
            card.setCardBackgroundColor(colorDefault);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dpToPx(8);
            card.setLayoutParams(cardLp);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));

            String stmtText = label + ") " + (opt.getContent() != null ? opt.getContent() : "");
            View contentView = KaTeXHelper.createOptionContentView(
                    this, stmtText, 13, ContextCompat.getColor(this, R.color.text_primary), null);
            row.addView(contentView);

            TextView btnDung = new TextView(this);
            btnDung.setText("Đúng");
            btnDung.setTextSize(12);
            btnDung.setGravity(Gravity.CENTER);
            btnDung.setTypeface(null, android.graphics.Typeface.BOLD);
            boolean isDung = Boolean.TRUE.equals(currentVal);
            btnDung.setTextColor(ContextCompat.getColor(this, isDung ? R.color.white : R.color.success));
            android.graphics.drawable.GradientDrawable gdDung = new android.graphics.drawable.GradientDrawable();
            gdDung.setColor(ContextCompat.getColor(this, isDung ? R.color.success : R.color.answer_correct));
            gdDung.setCornerRadius(dpToPx(6));
            btnDung.setBackground(gdDung);
            btnDung.setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6));
            LinearLayout.LayoutParams dungLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dungLp.leftMargin = dpToPx(6);
            dungLp.rightMargin = dpToPx(6);
            btnDung.setLayoutParams(dungLp);
            btnDung.setOnClickListener(v -> {
                currentTf.put(propKey, true);
                selectedAnswers.put(questionId, opt.getId());
                submitAnswer(questionId, opt.getId(), new HashMap<>(currentTf));
                displayBackendQuestion(currentBackendQuestion);
            });
            row.addView(btnDung);

            TextView btnSai = new TextView(this);
            btnSai.setText("Sai");
            btnSai.setTextSize(12);
            btnSai.setGravity(Gravity.CENTER);
            btnSai.setTypeface(null, android.graphics.Typeface.BOLD);
            boolean isSai = Boolean.FALSE.equals(currentVal);
            btnSai.setTextColor(ContextCompat.getColor(this, isSai ? R.color.white : R.color.error));
            android.graphics.drawable.GradientDrawable gdSai = new android.graphics.drawable.GradientDrawable();
            gdSai.setColor(ContextCompat.getColor(this, isSai ? R.color.error : R.color.answer_wrong));
            gdSai.setCornerRadius(dpToPx(6));
            btnSai.setBackground(gdSai);
            btnSai.setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6));
            btnSai.setOnClickListener(v -> {
                currentTf.put(propKey, false);
                selectedAnswers.put(questionId, opt.getId());
                submitAnswer(questionId, opt.getId(), new HashMap<>(currentTf));
                displayBackendQuestion(currentBackendQuestion);
            });
            row.addView(btnSai);

            card.addView(row);
            binding.llOptions.addView(card);
        }
    }

    private void renderMatchingWidget(
            Long questionId,
            List<Question.Option> opts,
            List<Question.MatchingChoice> matchingChoices
    ) {
        binding.llOptions.addView(createFormatBadge(
                "PHẦN 3: GHÉP HỢP (NỐI CẶP)", R.color.badge_match_text, R.color.badge_match_bg));

        List<String> choiceKeys = resolveMatchingChoiceKeys(matchingChoices);
        renderMatchingChoicesLegend(matchingChoices);

        Map<String, String> currentMatch = matchingAnswers.computeIfAbsent(questionId, k -> new HashMap<>());
        if (opts == null || opts.isEmpty()) return;

        for (int i = 0; i < opts.size(); i++) {
            Question.Option opt = opts.get(i);
            String itemKey = String.valueOf(i + 1);
            String selectedChoice = currentMatch.get(itemKey);

            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(dpToPx(8));
            card.setCardElevation(dpToPx(1));
            card.setStrokeWidth(dpToPx(1));
            card.setStrokeColor(strokeDefault);
            card.setCardBackgroundColor(colorDefault);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dpToPx(8);
            card.setLayoutParams(cardLp);

            LinearLayout container = new LinearLayout(this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));

            String itemText = (i + 1) + ". " + (opt.getOptionText() != null ? opt.getOptionText() : "");
            if (KaTeXHelper.containsMath(itemText)) {
                LinearLayout mathRow = new LinearLayout(this);
                mathRow.setOrientation(LinearLayout.HORIZONTAL);
                mathRow.addView(KaTeXHelper.createOptionContentView(
                        this, itemText, 13, ContextCompat.getColor(this, R.color.text_primary), null));
                container.addView(mathRow);
            } else {
                TextView tvItem = new TextView(this);
                tvItem.setText(itemText);
                tvItem.setTextSize(13);
                tvItem.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
                container.addView(tvItem);
            }

            LinearLayout chipsRow = new LinearLayout(this);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            chipsRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams chipsLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            chipsLp.topMargin = dpToPx(6);
            chipsRow.setLayoutParams(chipsLp);

            TextView tvPrompt = new TextView(this);
            tvPrompt.setText("Ghép với: ");
            tvPrompt.setTextSize(11);
            tvPrompt.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            chipsRow.addView(tvPrompt);

            Long optId = opt.getId();
            for (String ch : choiceKeys) {
                boolean isChosen = ch.equalsIgnoreCase(selectedChoice);
                TextView btnChip = new TextView(this);
                btnChip.setText(ch);
                btnChip.setTextSize(12);
                btnChip.setGravity(Gravity.CENTER);
                btnChip.setTypeface(null, android.graphics.Typeface.BOLD);
                btnChip.setTextColor(ContextCompat.getColor(this, isChosen ? R.color.white : R.color.chip_choice_text));
                android.graphics.drawable.GradientDrawable gdChip = new android.graphics.drawable.GradientDrawable();
                gdChip.setColor(ContextCompat.getColor(this, isChosen ? R.color.primary : R.color.chip_choice_bg));
                gdChip.setCornerRadius(dpToPx(6));
                btnChip.setBackground(gdChip);
                btnChip.setPadding(dpToPx(12), dpToPx(4), dpToPx(12), dpToPx(4));

                LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                chipLp.rightMargin = dpToPx(8);
                btnChip.setLayoutParams(chipLp);

                btnChip.setOnClickListener(v -> {
                    currentMatch.put(itemKey, ch);
                    selectedAnswers.put(questionId, optId);
                    submitAnswer(questionId, optId, new HashMap<>(currentMatch));
                    displayQuestion(currentQuestion);
                });
                chipsRow.addView(btnChip);
            }

            container.addView(chipsRow);
            card.addView(container);
            binding.llOptions.addView(card);
        }
    }

    private void renderBackendMatchingWidget(
            Long questionId,
            List<QuestionOptionContentResponse> opts,
            List<SessionQuestionContentResponse.MatchingChoiceDto> matchingChoices
    ) {
        binding.llOptions.addView(createFormatBadge(
                "PHẦN 3: GHÉP HỢP (NỐI CẶP)", R.color.badge_match_text, R.color.badge_match_bg));

        List<String> choiceKeys = resolveBackendMatchingChoiceKeys(matchingChoices);
        renderBackendMatchingChoicesLegend(matchingChoices);

        Map<String, String> currentMatch = matchingAnswers.computeIfAbsent(questionId, k -> new HashMap<>());
        if (opts == null || opts.isEmpty()) return;

        for (int i = 0; i < opts.size(); i++) {
            QuestionOptionContentResponse opt = opts.get(i);
            String itemKey = String.valueOf(i + 1);
            String selectedChoice = currentMatch.get(itemKey);

            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(dpToPx(8));
            card.setCardElevation(dpToPx(1));
            card.setStrokeWidth(dpToPx(1));
            card.setStrokeColor(strokeDefault);
            card.setCardBackgroundColor(colorDefault);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dpToPx(8);
            card.setLayoutParams(cardLp);

            LinearLayout container = new LinearLayout(this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));

            String itemText = (i + 1) + ". " + (opt.getContent() != null ? opt.getContent() : "");
            if (KaTeXHelper.containsMath(itemText)) {
                LinearLayout mathRow = new LinearLayout(this);
                mathRow.setOrientation(LinearLayout.HORIZONTAL);
                mathRow.addView(KaTeXHelper.createOptionContentView(
                        this, itemText, 13, ContextCompat.getColor(this, R.color.text_primary), null));
                container.addView(mathRow);
            } else {
                TextView tvItem = new TextView(this);
                tvItem.setText(itemText);
                tvItem.setTextSize(13);
                tvItem.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
                container.addView(tvItem);
            }

            LinearLayout chipsRow = new LinearLayout(this);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            chipsRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams chipsLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            chipsLp.topMargin = dpToPx(6);
            chipsRow.setLayoutParams(chipsLp);

            TextView tvPrompt = new TextView(this);
            tvPrompt.setText("Ghép với: ");
            tvPrompt.setTextSize(11);
            tvPrompt.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            chipsRow.addView(tvPrompt);

            for (String ch : choiceKeys) {
                boolean isChosen = ch.equalsIgnoreCase(selectedChoice);
                TextView btnChip = new TextView(this);
                btnChip.setText(ch);
                btnChip.setTextSize(12);
                btnChip.setGravity(Gravity.CENTER);
                btnChip.setTypeface(null, android.graphics.Typeface.BOLD);
                btnChip.setTextColor(ContextCompat.getColor(this, isChosen ? R.color.white : R.color.chip_choice_text));
                android.graphics.drawable.GradientDrawable gdChip = new android.graphics.drawable.GradientDrawable();
                gdChip.setColor(ContextCompat.getColor(this, isChosen ? R.color.primary : R.color.chip_choice_bg));
                gdChip.setCornerRadius(dpToPx(6));
                btnChip.setBackground(gdChip);
                btnChip.setPadding(dpToPx(12), dpToPx(4), dpToPx(12), dpToPx(4));

                LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                chipLp.rightMargin = dpToPx(8);
                btnChip.setLayoutParams(chipLp);

                btnChip.setOnClickListener(v -> {
                    currentMatch.put(itemKey, ch);
                    selectedAnswers.put(questionId, opt.getId());
                    submitAnswer(questionId, opt.getId(), new HashMap<>(currentMatch));
                    displayBackendQuestion(currentBackendQuestion);
                });
                chipsRow.addView(btnChip);
            }

            container.addView(chipsRow);
            card.addView(container);
            binding.llOptions.addView(card);
        }
    }

    private List<String> resolveMatchingChoiceKeys(List<Question.MatchingChoice> matchingChoices) {
        List<String> keys = new ArrayList<>();
        if (matchingChoices != null) {
            for (Question.MatchingChoice choice : matchingChoices) {
                if (choice != null && choice.getKey() != null && !choice.getKey().trim().isEmpty()) {
                    keys.add(choice.getKey().trim());
                }
            }
        }
        if (keys.isEmpty()) {
            keys.add("A");
            keys.add("B");
            keys.add("C");
            keys.add("D");
        }
        return keys;
    }

    private List<String> resolveBackendMatchingChoiceKeys(
            List<SessionQuestionContentResponse.MatchingChoiceDto> matchingChoices
    ) {
        List<String> keys = new ArrayList<>();
        if (matchingChoices != null) {
            for (SessionQuestionContentResponse.MatchingChoiceDto choice : matchingChoices) {
                if (choice != null && choice.getKey() != null && !choice.getKey().trim().isEmpty()) {
                    keys.add(choice.getKey().trim());
                }
            }
        }
        if (keys.isEmpty()) {
            keys.add("A");
            keys.add("B");
            keys.add("C");
            keys.add("D");
        }
        return keys;
    }

    private void renderMatchingChoicesLegend(List<Question.MatchingChoice> matchingChoices) {
        if (matchingChoices == null || matchingChoices.isEmpty()) return;
        List<String> lines = new ArrayList<>();
        for (Question.MatchingChoice choice : matchingChoices) {
            if (choice != null && choice.getKey() != null && choice.getText() != null
                    && !choice.getText().trim().isEmpty()
                    && !choice.getText().trim().equalsIgnoreCase(choice.getKey().trim())) {
                lines.add(choice.getKey().trim() + ". " + choice.getText().trim());
            }
        }
        addMatchingLegendCard(lines);
    }

    private void renderBackendMatchingChoicesLegend(
            List<SessionQuestionContentResponse.MatchingChoiceDto> matchingChoices
    ) {
        if (matchingChoices == null || matchingChoices.isEmpty()) return;
        List<String> lines = new ArrayList<>();
        for (SessionQuestionContentResponse.MatchingChoiceDto choice : matchingChoices) {
            if (choice != null && choice.getKey() != null && choice.getText() != null
                    && !choice.getText().trim().isEmpty()
                    && !choice.getText().trim().equalsIgnoreCase(choice.getKey().trim())) {
                lines.add(choice.getKey().trim() + ". " + choice.getText().trim());
            }
        }
        addMatchingLegendCard(lines);
    }

    private void addMatchingLegendCard(List<String> lines) {
        if (lines.isEmpty()) return;
        MaterialCardView legendCard = new MaterialCardView(this);
        legendCard.setRadius(dpToPx(8));
        legendCard.setCardElevation(0);
        legendCard.setStrokeWidth(dpToPx(1));
        legendCard.setStrokeColor(ContextCompat.getColor(this, R.color.stroke_legend));
        legendCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface_legend));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dpToPx(10);
        legendCard.setLayoutParams(cardLp);

        TextView tvLegend = new TextView(this);
        tvLegend.setText(android.text.TextUtils.join("\n", lines));
        tvLegend.setTextSize(13);
        tvLegend.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tvLegend.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));
        legendCard.addView(tvLegend);
        binding.llOptions.addView(legendCard);
    }

    private void renderShortAnswerWidget(Long questionId) {
        binding.llOptions.addView(createFormatBadge(
                "PHẦN 4: ĐIỀN SỐ / TRẢ LỜI NGẮN", R.color.badge_sa_text, R.color.badge_sa_bg));

        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dpToPx(10));
        card.setCardElevation(dpToPx(1));
        card.setStrokeWidth(dpToPx(1));
        card.setStrokeColor(strokeDefault);
        card.setCardBackgroundColor(colorDefault);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dpToPx(10);
        card.setLayoutParams(cardLp);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dpToPx(14), dpToPx(14), dpToPx(14), dpToPx(14));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("Nhập kết quả hoặc đáp án của bạn:");
        tvTitle.setTextSize(14);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        container.addView(tvTitle);

        android.widget.EditText etAnswer = new android.widget.EditText(this);
        etAnswer.setHint("Ví dụ: 37 hoặc 7.44…");
        etAnswer.setTextSize(15);
        etAnswer.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        etAnswer.setHintTextColor(ContextCompat.getColor(this, R.color.text_hint));
        etAnswer.setSingleLine(true);
        etAnswer.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setColor(ContextCompat.getColor(this, R.color.surface_subtle));
        gd.setCornerRadius(dpToPx(8));
        gd.setStroke(dpToPx(1), strokeDefault);
        etAnswer.setBackground(gd);
        etAnswer.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));
        String currentVal = shortAnswers.get(questionId);
        if (currentVal != null) {
            etAnswer.setText(currentVal);
        }
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = dpToPx(8);
        etLp.bottomMargin = dpToPx(12);
        etAnswer.setLayoutParams(etLp);
        etAnswer.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                String raw = s != null ? s.toString() : "";
                shortAnswerSyncHelper.onTextChanged(questionId, raw, shortAnswers, selectedAnswers);
                scheduleDebouncedShortAnswerSync(questionId);
            }
        });
        container.addView(etAnswer);

        com.google.android.material.button.MaterialButton btnSave =
                new com.google.android.material.button.MaterialButton(this);
        btnSave.setText(currentVal != null && !currentVal.isEmpty() ? "Cập nhật đáp án" : "Lưu đáp án");
        btnSave.setCornerRadius(dpToPx(8));
        btnSave.setBackgroundColor(ContextCompat.getColor(this, R.color.primary));
        btnSave.setTextColor(ContextCompat.getColor(this, R.color.white));
        btnSave.setOnClickListener(v -> {
            cancelPendingShortAnswerDebounce();
            String raw = etAnswer.getText() != null ? etAnswer.getText().toString() : "";
            String textVal = shortAnswerSyncHelper.onTextChanged(questionId, raw, shortAnswers, selectedAnswers);
            flushDirtyShortAnswer(questionId, null);
            if (!textVal.isEmpty()) {
                btnSave.setText("Cập nhật đáp án");
                Toast.makeText(this, "Đã lưu đáp án: " + textVal, Toast.LENGTH_SHORT).show();
            } else {
                btnSave.setText("Lưu đáp án");
                Toast.makeText(this, "Đã xóa đáp án", Toast.LENGTH_SHORT).show();
            }
        });
        container.addView(btnSave);

        card.addView(container);
        binding.llOptions.addView(card);
    }

    private void renderSingleChoiceWidget(Long questionId, List<Question.Option> opts, Long alreadySelected) {
        binding.llOptions.addView(createFormatBadge(
                "PHẦN 2: TRẮC NGHIỆM 4 LỰA CHỌN", R.color.badge_sc_text, R.color.badge_sc_bg));

        for (int i = 0; i < opts.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dpToPx(10);
            row.setLayoutParams(rowLp);

            MaterialCardView card1 = buildOptionCard(opts.get(i), questionId, alreadySelected);
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp1.rightMargin = dpToPx(5);
            card1.setLayoutParams(lp1);
            row.addView(card1);

            if (i + 1 < opts.size()) {
                MaterialCardView card2 = buildOptionCard(opts.get(i + 1), questionId, alreadySelected);
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp2.leftMargin = dpToPx(5);
                card2.setLayoutParams(lp2);
                row.addView(card2);
            } else {
                View placeholder = new View(this);
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp2.leftMargin = dpToPx(5);
                placeholder.setLayoutParams(lp2);
                row.addView(placeholder);
            }

            binding.llOptions.addView(row);
        }
    }

    private void renderBackendSingleChoiceWidget(Long questionId, List<QuestionOptionContentResponse> opts, Long alreadySelected) {
        binding.llOptions.addView(createFormatBadge(
                "PHẦN 2: TRẮC NGHIỆM 4 LỰA CHỌN", R.color.badge_sc_text, R.color.badge_sc_bg));

        for (int i = 0; i < opts.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dpToPx(10);
            row.setLayoutParams(rowLp);

            MaterialCardView card1 = buildBackendOptionCard(
                    opts.get(i), questionId, alreadySelected, i);
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp1.rightMargin = dpToPx(5);
            card1.setLayoutParams(lp1);
            row.addView(card1);

            if (i + 1 < opts.size()) {
                MaterialCardView card2 = buildBackendOptionCard(
                        opts.get(i + 1), questionId, alreadySelected, i + 1);
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp2.leftMargin = dpToPx(5);
                card2.setLayoutParams(lp2);
                row.addView(card2);
            } else {
                View placeholder = new View(this);
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp2.leftMargin = dpToPx(5);
                placeholder.setLayoutParams(lp2);
                row.addView(placeholder);
            }

            binding.llOptions.addView(row);
        }
    }


    private void setQuestionTextWithMath(String fullText) {
        com.example.v_sat_compass.util.KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestionText, fullText);
    }


    private void bindPassageWidget(com.example.v_sat_compass.data.model.QuestionGroup group) {
        bindAudioPlayer(group);
        boolean hasPassageImage = group != null && group.getImageUrl() != null && !group.getImageUrl().trim().isEmpty();
        if (group != null && (group.getTitle() != null || group.getPassageText() != null || hasPassageImage)) {
            binding.cardPassage.setVisibility(View.VISIBLE);
            String title = group.getTitle() != null && !group.getTitle().trim().isEmpty()
                    ? group.getTitle()
                    : "NGỮ LIỆU CHUNG / ĐỌC HIỂU";
            binding.tvPassageTitle.setText(title);
            String text = group.getPassageText() != null ? group.getPassageText() : "";
            com.example.v_sat_compass.util.KaTeXHelper.renderOrText(binding.wvPassageMath, binding.tvPassageText, text);
            AvatarLoader.loadMediaImage(this, binding.ivPassageImage, group.getImageUrl());
        } else {
            binding.cardPassage.setVisibility(View.GONE);
            binding.ivPassageImage.setVisibility(View.GONE);
        }
    }

    private void bindAudioPlayer(QuestionGroup group) {
        boolean hasAudio = group != null && (
                (group.getAudioUrl() != null && !group.getAudioUrl().trim().isEmpty())
                        || group.isAudioProtected()
        );
        if (hasAudio) {
            binding.layoutAudioPlayer.setVisibility(View.VISIBLE);
            long groupId = group.getId() != null
                    ? group.getId()
                    : (long) Math.abs((group.getAudioUrl() != null ? group.getAudioUrl() : "protected").hashCode());
            int maxPlays = group.getMaxPlays() != null ? group.getMaxPlays() : AudioPlayLimiter.DEFAULT_MAX_PLAYS;
            if (audioPlayLimiter != null) {
                audioPlayLimiter.setGroupMaxPlays(groupId, maxPlays);
            }

            if (currentAudioGroupId != null && !currentAudioGroupId.equals(groupId)) {
                stopAudioPlayback();
            }
            if (audioPlayer != null && (isAudioPlaying || isAudioPaused)) {
                currentAudioGroupId = groupId;
            }
            updateAudioPlayerUI(groupId, group);
        } else {
            binding.layoutAudioPlayer.setVisibility(View.GONE);
            if (currentAudioGroupId != null || audioPlayer != null) {
                stopAudioPlayback();
            }
        }
    }

    private void updateAudioPlayerUI(long groupId, QuestionGroup group) {
        int remaining = audioPlayLimiter != null ? audioPlayLimiter.getRemainingPlays(groupId) : 0;
        int max = audioPlayLimiter != null ? audioPlayLimiter.getMaxPlays(groupId) : AudioPlayLimiter.DEFAULT_MAX_PLAYS;
        binding.tvAudioRemainingPlays.setText("Lượt nghe còn lại: " + remaining + "/" + max);

        boolean canResume = audioPlayLimiter != null
                && audioPlayLimiter.canResumePausedPlayback(audioPlayer != null, isAudioPaused, currentAudioGroupId, groupId);

        if (audioRequestInFlight) {
            binding.btnAudioPlayPause.setEnabled(false);
            binding.btnAudioPlayPause.setText("Đang tải…");
        } else if (isAudioPlaying) {
            binding.btnAudioPlayPause.setEnabled(true);
            binding.btnAudioPlayPause.setText("Tạm dừng");
        } else if (canResume) {
            binding.btnAudioPlayPause.setEnabled(true);
            binding.btnAudioPlayPause.setText("Tiếp tục");
        } else if (remaining <= 0) {
            binding.btnAudioPlayPause.setEnabled(false);
            binding.btnAudioPlayPause.setText("Hết lượt nghe");
        } else {
            binding.btnAudioPlayPause.setEnabled(true);
            binding.btnAudioPlayPause.setText("Nghe Audio");
        }

        binding.btnAudioPlayPause.setOnClickListener(v -> handleAudioPlayPause(groupId, group));
    }

    private void stopAudioPlayback() {
        isAudioPlaying = false;
        isAudioPaused = false;
        if (audioPlayer != null) {
            try {
                if (audioPlayer.isPlaying()) {
                    audioPlayer.stop();
                }
            } catch (Exception ignored) {}
            try {
                audioPlayer.release();
            } catch (Exception ignored) {}
            audioPlayer = null;
        }
        currentAudioGroupId = null;
        if (binding != null && binding.btnAudioPlayPause != null) {
            binding.btnAudioPlayPause.setText("Nghe Audio");
        }
    }

    private void handleAudioPlayPause(long groupId, QuestionGroup group) {
        if (audioRequestInFlight) return;
        String fallbackAudioUrl = group != null ? group.getAudioUrl() : null;

        if (isAudioPlaying) {
            if (audioPlayer != null) {
                try {
                    audioPlayer.pause();
                    isAudioPaused = true;
                } catch (Exception ignored) {
                    stopAudioPlayback();
                }
            }
            isAudioPlaying = false;
            binding.btnAudioPlayPause.setText(isAudioPaused ? "Tiếp tục" : "Nghe Audio");
            return;
        }

        if (audioPlayLimiter != null && audioPlayLimiter.canResumePausedPlayback(
                audioPlayer != null, isAudioPaused, currentAudioGroupId, groupId)) {
            try {
                audioPlayer.start();
                isAudioPlaying = true;
                isAudioPaused = false;
                binding.btnAudioPlayPause.setText("Tạm dừng");
                return;
            } catch (Exception ignored) {
                stopAudioPlayback();
            }
        }

        if (audioPlayLimiter != null && !audioPlayLimiter.canPlay(groupId)) {
            binding.btnAudioPlayPause.setEnabled(false);
            binding.btnAudioPlayPause.setText("Hết lượt nghe");
            return;
        }

        // Preserve offline AES-GCM decrypted audio playback first
        java.io.File localAudio = OfflineExamRepository.getInstance().getDecryptedAudioFile(this, examId, groupId);
        if (localAudio != null && localAudio.exists()) {
            if (audioPlayLimiter != null) {
                audioPlayLimiter.recordPlay(groupId);
            }
            updateAudioPlayerUI(groupId, group);
            startAudioPlayerWithSource(groupId, group, localAudio.getAbsolutePath());
            return;
        }

        // Online remote session: sync play limit & fetch presigned/protected streamUrl from server
        if (hasRemoteSession && sessionId != null && !offlineDownloadedSession && group != null && group.getId() != null) {
            audioRequestInFlight = true;
            updateAudioPlayerUI(groupId, group);
            Map<String, String> body = Collections.singletonMap("audioKey", "g:" + group.getId());
            examApi.recordAudioPlay(sessionId, body).enqueue(new Callback<ApiResponse<AudioPlayResponse>>() {
                @Override
                public void onResponse(Call<ApiResponse<AudioPlayResponse>> call,
                                       Response<ApiResponse<AudioPlayResponse>> response) {
                    audioRequestInFlight = false;
                    if (binding == null || isFinishing() || isDestroyed()) return;
                    if (response.isSuccessful() && response.body() != null
                            && response.body().isSuccess() && response.body().getData() != null) {
                        AudioPlayResponse data = response.body().getData();
                        if (audioPlayLimiter != null) {
                            if (data.getMaxPlays() > 0) {
                                audioPlayLimiter.setGroupMaxPlays(groupId, data.getMaxPlays());
                            }
                            audioPlayLimiter.setPlayCount(groupId, data.getPlayCount());
                        }
                        String streamUrl = data.getAudioUrl() != null && !data.getAudioUrl().trim().isEmpty()
                                ? data.getAudioUrl()
                                : fallbackAudioUrl;
                        updateAudioPlayerUI(groupId, group);
                        if (streamUrl != null && !streamUrl.trim().isEmpty()) {
                            startAudioPlayerWithSource(groupId, group, OfflineExamRepository.resolveAudioUrl(streamUrl));
                        } else {
                            Toast.makeText(ExamSessionActivity.this,
                                    "Không có đường dẫn âm thanh cho phần nghe này", Toast.LENGTH_SHORT).show();
                        }
                    } else if (response.code() == 409) {
                        if (audioPlayLimiter != null) {
                            audioPlayLimiter.setPlayCount(groupId, audioPlayLimiter.getMaxPlays(groupId));
                        }
                        updateAudioPlayerUI(groupId, group);
                        Toast.makeText(ExamSessionActivity.this,
                                "Đã hết số lượt nghe tối đa cho phần nghe này", Toast.LENGTH_SHORT).show();
                    } else {
                        updateAudioPlayerUI(groupId, group);
                        Toast.makeText(ExamSessionActivity.this,
                                "Không thể tải âm thanh từ máy chủ", Toast.LENGTH_SHORT).show();
                    }
                }

                @Override
                public void onFailure(Call<ApiResponse<AudioPlayResponse>> call, Throwable t) {
                    audioRequestInFlight = false;
                    if (binding == null || isFinishing() || isDestroyed()) return;
                    if (fallbackAudioUrl != null && !fallbackAudioUrl.trim().isEmpty()
                            && (group == null || !group.isAudioProtected())) {
                        if (audioPlayLimiter != null) {
                            audioPlayLimiter.recordPlay(groupId);
                        }
                        updateAudioPlayerUI(groupId, group);
                        startAudioPlayerWithSource(groupId, group, OfflineExamRepository.resolveAudioUrl(fallbackAudioUrl));
                    } else {
                        updateAudioPlayerUI(groupId, group);
                        Toast.makeText(ExamSessionActivity.this,
                                "Lỗi mạng khi tải phần nghe", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            return;
        }

        // Local/unprotected fallback
        if (fallbackAudioUrl == null || fallbackAudioUrl.trim().isEmpty()) {
            Toast.makeText(this, "Không tìm thấy tệp âm thanh cho câu hỏi này", Toast.LENGTH_SHORT).show();
            return;
        }
        if (audioPlayLimiter != null) {
            audioPlayLimiter.recordPlay(groupId);
        }
        updateAudioPlayerUI(groupId, group);
        startAudioPlayerWithSource(groupId, group, OfflineExamRepository.resolveAudioUrl(fallbackAudioUrl));
    }

    private void startAudioPlayerWithSource(long groupId, QuestionGroup group, String dataSource) {
        stopAudioPlayback();
        audioPlayer = new MediaPlayer();
        currentAudioGroupId = groupId;
        try {
            audioPlayer.setDataSource(dataSource);
            audioPlayer.setOnPreparedListener(mp -> {
                if (binding == null || isFinishing() || isDestroyed() || mp != audioPlayer) {
                    try { mp.release(); } catch (Exception ignored) {}
                    return;
                }
                mp.start();
                isAudioPlaying = true;
                isAudioPaused = false;
                binding.btnAudioPlayPause.setText("Tạm dừng");
            });
            audioPlayer.setOnCompletionListener(mp -> {
                isAudioPlaying = false;
                isAudioPaused = false;
                try {
                    mp.release();
                } catch (Exception ignored) {}
                if (audioPlayer == mp) {
                    audioPlayer = null;
                }
                currentAudioGroupId = null;
                if (binding == null || isFinishing() || isDestroyed()) return;
                int rem = audioPlayLimiter != null ? audioPlayLimiter.getRemainingPlays(groupId) : 0;
                int m = audioPlayLimiter != null ? audioPlayLimiter.getMaxPlays(groupId) : AudioPlayLimiter.DEFAULT_MAX_PLAYS;
                binding.tvAudioRemainingPlays.setText("Lượt nghe còn lại: " + rem + "/" + m);
                if (rem <= 0) {
                    binding.btnAudioPlayPause.setEnabled(false);
                    binding.btnAudioPlayPause.setText("Hết lượt nghe");
                } else {
                    binding.btnAudioPlayPause.setEnabled(true);
                    binding.btnAudioPlayPause.setText("Nghe lại");
                }
            });
            audioPlayer.setOnErrorListener((mp, what, extra) -> {
                isAudioPlaying = false;
                isAudioPaused = false;
                try {
                    mp.release();
                } catch (Exception ignored) {}
                if (audioPlayer == mp) {
                    audioPlayer = null;
                }
                currentAudioGroupId = null;
                if (binding != null && !isFinishing() && !isDestroyed()) {
                    binding.btnAudioPlayPause.setText("Lỗi phát audio");
                }
                return true;
            });
            audioPlayer.prepareAsync();
        } catch (Exception e) {
            stopAudioPlayback();
            if (binding != null && !isFinishing() && !isDestroyed()) {
                binding.btnAudioPlayPause.setText("Lỗi phát audio");
            }
        }
    }

    private void displayQuestion(Question question) {
        bindPassageWidget(question != null ? question.getQuestionGroup() : null);
        if (question == null) {
            binding.tvQuestionText.setText("Không thể tải câu hỏi");
            binding.ivQuestionImage.setVisibility(View.GONE);
            binding.llOptions.removeAllViews();
            return;
        }
        String content = question.getQuestionText();
        if (content == null || content.trim().isEmpty()) {
            content = "(Câu hỏi chưa có nội dung)";
        }
        setQuestionTextWithMath("Câu " + (currentIndex + 1) + ": " + content);
        AvatarLoader.loadMediaImage(this, binding.ivQuestionImage, question.getImageUrl());
        binding.llOptions.removeAllViews();

        List<Question.Option> opts = question.getOptions();
        Long alreadySelected = selectedAnswers.get(question.getId());
        String qType = resolveQuestionType(question, null);

        if ("SHORT_ANSWER".equalsIgnoreCase(qType) || "FILL_IN_BLANK".equalsIgnoreCase(qType)) {
            renderShortAnswerWidget(question.getId());
            return;
        }
        if (opts == null || opts.isEmpty()) return;

        if ("TRUE_FALSE".equalsIgnoreCase(qType)) {
            renderTrueFalseWidget(question.getId(), opts);
        } else if ("MATCHING".equalsIgnoreCase(qType)) {
            renderMatchingWidget(question.getId(), opts, question.getMatchingChoices());
        } else {
            renderSingleChoiceWidget(question.getId(), opts, alreadySelected);
        }
    }

    private MaterialCardView buildOptionCard(Question.Option option, Long questionId, Long alreadySelected) {
        boolean isSelected = option.getId() != null && option.getId().equals(alreadySelected);

        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dpToPx(10));
        card.setCardElevation(isSelected ? dpToPx(3) : dpToPx(1));
        card.setStrokeWidth(dpToPx(isSelected ? 2 : 1));
        card.setStrokeColor(isSelected ? strokeSelected : strokeDefault);
        card.setCardBackgroundColor(isSelected ? colorSelected : colorDefault);
        card.setTag(option.getId());

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dpToPx(12), dpToPx(14), dpToPx(12), dpToPx(14));

        // Label: A, B, C, D
        TextView tvLabel = new TextView(this);
        String label = option.getOptionLabel() != null ? option.getOptionLabel() : "";
        tvLabel.setText(label + ".");
        tvLabel.setTextSize(15);
        tvLabel.setTextColor(isSelected
                ? ContextCompat.getColor(this, R.color.primary)
                : ContextCompat.getColor(this, R.color.text_secondary));
        tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        labelLp.rightMargin = dpToPx(8);
        tvLabel.setLayoutParams(labelLp);

        View contentView = KaTeXHelper.createOptionContentView(
                this, option.getOptionText(), 14, ContextCompat.getColor(this, R.color.text_primary), card);

        inner.addView(tvLabel);
        inner.addView(wrapOptionContentWithImage(contentView, option.getImageUrl()));

        // Checkmark if selected
        if (isSelected) {
            TextView tvCheck = new TextView(this);
            tvCheck.setText("✓");
            tvCheck.setTextSize(16);
            tvCheck.setTextColor(ContextCompat.getColor(this, R.color.primary));
            tvCheck.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            checkLp.leftMargin = dpToPx(6);
            tvCheck.setLayoutParams(checkLp);
            inner.addView(tvCheck);
        }

        card.addView(inner);

        card.setOnClickListener(v -> {
            selectedAnswers.put(questionId, option.getId());
            displayQuestion(currentQuestion);
            submitAnswer(questionId, option.getId());
        });

        return card;
    }

    private void displayBackendQuestion(SessionQuestionContentResponse question) {
        bindPassageWidget(question != null ? question.getQuestionGroup() : null);
        if (question == null) {
            binding.tvQuestionText.setText("Không thể tải nội dung câu hỏi từ máy chủ");
            binding.ivQuestionImage.setVisibility(View.GONE);
            binding.llOptions.removeAllViews();
            return;
        }
        String content = question.getContent();
        if (content == null || content.trim().isEmpty()) {
            content = "(Câu hỏi chưa có nội dung)";
        }
        setQuestionTextWithMath("Câu " + (currentIndex + 1) + ": " + content);
        AvatarLoader.loadMediaImage(this, binding.ivQuestionImage, question.getImageUrl());
        binding.llOptions.removeAllViews();

        List<QuestionOptionContentResponse> opts = question.getOptions();
        Long questionId = question.getId();
        Long alreadySelected = selectedAnswers.get(questionId);
        String qType = resolveQuestionType(null, question);

        if ("TRUE_FALSE".equalsIgnoreCase(qType)) {
            renderBackendTrueFalseWidget(questionId, opts);
        } else if ("MATCHING".equalsIgnoreCase(qType)) {
            renderBackendMatchingWidget(questionId, opts, question.getMatchingChoices());
        } else if ("SHORT_ANSWER".equalsIgnoreCase(qType) || "FILL_IN_BLANK".equalsIgnoreCase(qType)) {
            renderShortAnswerWidget(questionId);
        } else {
            renderBackendSingleChoiceWidget(questionId, opts, alreadySelected);
        }
    }

    private MaterialCardView buildBackendOptionCard(
            QuestionOptionContentResponse option,
            Long questionId,
            Long alreadySelected,
            int optionIndex
    ) {
        Long optionId = option.getId();
        boolean isSelected = optionId != null && optionId.equals(alreadySelected);

        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dpToPx(10));
        card.setCardElevation(isSelected ? dpToPx(3) : dpToPx(1));
        card.setStrokeWidth(dpToPx(isSelected ? 2 : 1));
        card.setStrokeColor(isSelected ? strokeSelected : strokeDefault);
        card.setCardBackgroundColor(isSelected ? colorSelected : colorDefault);
        card.setTag(optionId);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dpToPx(12), dpToPx(14), dpToPx(12), dpToPx(14));

        TextView tvLabel = new TextView(this);
        tvLabel.setText(String.valueOf((char) ('A' + optionIndex)) + ".");
        tvLabel.setTextSize(15);
        tvLabel.setTextColor(isSelected
                ? ContextCompat.getColor(this, R.color.primary)
                : ContextCompat.getColor(this, R.color.text_secondary));
        tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        labelLp.rightMargin = dpToPx(8);
        tvLabel.setLayoutParams(labelLp);

        View contentView = KaTeXHelper.createOptionContentView(
                this, option.getContent(), 14, ContextCompat.getColor(this, R.color.text_primary), card);

        inner.addView(tvLabel);
        inner.addView(wrapOptionContentWithImage(contentView, option.getImageUrl()));

        if (isSelected) {
            TextView tvCheck = new TextView(this);
            tvCheck.setText("✓");
            tvCheck.setTextSize(16);
            tvCheck.setTextColor(ContextCompat.getColor(this, R.color.primary));
            tvCheck.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            checkLp.leftMargin = dpToPx(6);
            tvCheck.setLayoutParams(checkLp);
            inner.addView(tvCheck);
        }

        card.addView(inner);
        card.setOnClickListener(v -> {
            selectedAnswers.put(questionId, optionId);
            displayBackendQuestion(currentBackendQuestion);
            submitAnswer(questionId, optionId);
        });

        return card;
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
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

        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(dpToPx(160));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        imgLp.topMargin = dpToPx(6);
        iv.setLayoutParams(imgLp);
        AvatarLoader.loadMediaImage(this, iv, imageUrl);
        col.addView(iv);
        return col;
    }

    private void scheduleDebouncedShortAnswerSync(Long questionId) {
        cancelPendingShortAnswerDebounce();
        if (questionId == null) return;
        pendingShortAnswerSyncRunnable = () -> {
            pendingShortAnswerSyncRunnable = null;
            if (isFinishing() || isDestroyed()) return;
            flushDirtyShortAnswer(questionId, null);
        };
        shortAnswerDebounceHandler.postDelayed(pendingShortAnswerSyncRunnable, SHORT_ANSWER_DEBOUNCE_MS);
    }

    private void cancelPendingShortAnswerDebounce() {
        if (pendingShortAnswerSyncRunnable != null) {
            shortAnswerDebounceHandler.removeCallbacks(pendingShortAnswerSyncRunnable);
            pendingShortAnswerSyncRunnable = null;
        }
    }

    private void flushDirtyShortAnswer(Long questionId, Runnable onDone) {
        if (questionId == null || !shortAnswerSyncHelper.isDirty(questionId)) {
            if (onDone != null) onDone.run();
            return;
        }
        String raw = shortAnswers.get(questionId);
        String trimmed = raw != null ? raw.trim() : "";
        shortAnswerSyncHelper.markSynced(questionId, trimmed, shortAnswers);
        Map<String, Object> payload = ShortAnswerSyncHelper.buildPayload(trimmed);
        submitAnswer(questionId, null, payload, success -> {
            if (!success) {
                shortAnswerSyncHelper.markDirty(questionId);
            }
            if (onDone != null) onDone.run();
        });
    }

    private void flushAllDirtyShortAnswers() {
        flushAllDirtyShortAnswersThen(null);
    }

    private void flushAllDirtyShortAnswersThen(Runnable onAllFinished) {
        cancelPendingShortAnswerDebounce();
        Map<Long, String> dirty = shortAnswerSyncHelper.collectDirtyEntries(shortAnswers);
        if (dirty.isEmpty() || !hasRemoteSession || sessionId == null || (clientSideProcessing && !backendExamContent)) {
            for (Map.Entry<Long, String> entry : dirty.entrySet()) {
                shortAnswerSyncHelper.markSynced(entry.getKey(), entry.getValue(), shortAnswers);
            }
            if (onAllFinished != null) onAllFinished.run();
            return;
        }
        AtomicInteger remaining = new AtomicInteger(dirty.size());
        for (Map.Entry<Long, String> entry : dirty.entrySet()) {
            Long qId = entry.getKey();
            String val = entry.getValue();
            shortAnswerSyncHelper.markSynced(qId, val, shortAnswers);
            submitAnswer(qId, null, ShortAnswerSyncHelper.buildPayload(val), success -> {
                if (!success) {
                    shortAnswerSyncHelper.markDirty(qId);
                }
                if (remaining.decrementAndGet() == 0 && onAllFinished != null) {
                    onAllFinished.run();
                }
            });
        }
    }

    private interface SubmitAnswerCallback {
        void onComplete(boolean success);
    }

    private void submitAnswer(Long questionId, Long optionId) {
        submitAnswer(questionId, optionId, null, null);
    }

    private void submitAnswer(Long questionId, Long optionId, Map<String, Object> payload) {
        submitAnswer(questionId, optionId, payload, null);
    }

    private void submitAnswer(
            Long questionId,
            Long optionId,
            Map<String, Object> payload,
            SubmitAnswerCallback completionCallback
    ) {
        flushActiveQuestionTime();
        if (clientSideProcessing && !backendExamContent) {
            if (completionCallback != null) completionCallback.onComplete(true);
            return;
        }
        if (!hasRemoteSession || sessionId == null) {
            if (completionCallback != null) completionCallback.onComplete(true);
            return;
        }

        int spentSeconds = questionTimeSpentSeconds.getOrDefault(questionId, 0);
        Map<String, Object> body = new HashMap<>();
        body.put("questionId", questionId);
        if (optionId != null) {
            body.put("selectedOptionId", optionId);
        }
        if (payload != null && !payload.isEmpty()) {
            body.put("answerPayload", payload);
        }
        body.put("isBookmarked", bookmarkedQuestions.contains(questionId));
        body.put("timeSpentSeconds", Math.max(0, spentSeconds));

        examApi.submitAnswer(sessionId, body).enqueue(new Callback<ApiResponse<Void>>() {
            @Override
            public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                boolean ok = response.isSuccessful() && response.body() != null && response.body().isSuccess();
                if (!ok && backendExamContent && !isFinishing() && !isDestroyed()) {
                    Toast.makeText(ExamSessionActivity.this,
                            R.string.exam_save_answer_error, Toast.LENGTH_SHORT).show();
                }
                if (completionCallback != null) completionCallback.onComplete(ok);
            }

            @Override
            public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                if (backendExamContent && !isFinishing() && !isDestroyed()) {
                    Toast.makeText(ExamSessionActivity.this,
                            R.string.exam_save_answer_error, Toast.LENGTH_SHORT).show();
                }
                if (completionCallback != null) completionCallback.onComplete(false);
            }
        });
    }

    private void navigateQuestion(int direction) {
        flushAllDirtyShortAnswers();
        int newIndex = currentIndex + direction;
        if (newIndex >= 0 && newIndex < totalQuestions) {
            loadQuestion(newIndex);
        } else if (newIndex >= totalQuestions) {
            confirmSubmit();
        }
    }

    private void confirmSubmit() {
        flushAllDirtyShortAnswers();
        int answered = selectedAnswers.size();
        int unanswered = totalQuestions - answered;
        String msg = "Bạn đã làm " + answered + "/" + totalQuestions + " câu.";
        if (unanswered > 0) msg += "\nCòn " + unanswered + " câu chưa trả lời.";
        msg += "\n\nBạn có chắc chắn muốn nộp bài?";

        new AlertDialog.Builder(this)
                .setTitle("Nộp bài")
                .setMessage(msg)
                .setPositiveButton("Nộp bài", (d, w) -> submitExam())
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void submitExam() {
        if (submissionInProgress || sessionSubmitted) return;
        submissionInProgress = true;
        flushActiveQuestionTime();
        if (timer != null) {
            timer.cancel();
            timer = null;
        }

        if (backendExamContent && hasRemoteSession) {
            flushAllDirtyShortAnswersThen(this::submitBackendExam);
            return;
        }

        flushAllDirtyShortAnswers();
        sessionSubmitted = true;
        safeStopLockTask();

        if (clientSideProcessing) {
            submitClientSessionToServerOrQueue();
            return;
        }

        if (!hasRemoteSession || sessionId == null) {
            enqueueOfflineAndOpenPendingResult();
            return;
        }

        examApi.submitSession(sessionId).enqueue(new Callback<ApiResponse<ExamSession>>() {
            @Override
            public void onResponse(Call<ApiResponse<ExamSession>> call, Response<ApiResponse<ExamSession>> response) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    openResultWithServerScore(response.body().getData(), false);
                } else {
                    restoreExamAfterSubmitFailure(extractApiErrorMessage(response, "Lỗi nộp bài. Vui lòng thử lại."));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<ExamSession>> call, Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                enqueueOfflineAndOpenPendingResult();
            }
        });
    }

    private void submitBackendExam() {
        if (isFinishing() || isDestroyed()) return;
        if (sessionId == null) {
            restoreExamAfterSubmitFailure(getString(R.string.exam_no_backend_session));
            return;
        }

        examApi.submitSession(sessionId).enqueue(new Callback<ApiResponse<ExamSession>>() {
            @Override
            public void onResponse(Call<ApiResponse<ExamSession>> call, Response<ApiResponse<ExamSession>> response) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    sessionSubmitted = true;
                    safeStopLockTask();
                    persistBackendReviewSnapshot();
                    openResultWithServerScore(response.body().getData(), true);
                } else {
                    restoreExamAfterSubmitFailure(extractApiErrorMessage(response, getString(R.string.exam_submit_error)));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<ExamSession>> call, Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                restoreExamAfterSubmitFailure(getString(R.string.exam_submit_error));
            }
        });
    }

    private void restoreExamAfterSubmitFailure(String errorMessage) {
        submissionInProgress = false;
        sessionSubmitted = false;
        if (remainingTimeMillis > 0L) {
            startTimer(remainingTimeMillis);
        }
        if (isProctoringActive() && !lockTaskStarted) {
            try {
                startLockTask();
                lockTaskStarted = true;
                lockTaskStartTimestamp = System.currentTimeMillis();
            } catch (Exception ignored) {}
        }
        Toast.makeText(ExamSessionActivity.this, errorMessage, Toast.LENGTH_LONG).show();
    }

    private static String extractApiErrorMessage(Response<?> response, String fallback) {
        if (response != null) {
            if (response.body() instanceof ApiResponse) {
                ApiResponse<?> body = (ApiResponse<?>) response.body();
                if (body.getError() != null && body.getError().getMessage() != null
                        && !body.getError().getMessage().trim().isEmpty()) {
                    return body.getError().getMessage().trim();
                }
                if (body.getMessage() != null && !body.getMessage().trim().isEmpty()) {
                    return body.getMessage().trim();
                }
            }
            try {
                ResponseBody errBody = response.errorBody();
                if (errBody != null) {
                    String raw = errBody.string();
                    JSONObject json = new JSONObject(raw);
                    JSONObject errObj = json.optJSONObject("error");
                    if (errObj != null) {
                        String msg = errObj.optString("message", "").trim();
                        if (!msg.isEmpty()) return msg;
                    }
                    String msg = json.optString("message", "").trim();
                    if (!msg.isEmpty()) return msg;
                }
            } catch (Exception ignored) {}
        }
        return fallback;
    }

    private String buildAllAnswerPayloadsJson() {
        Map<Long, Map<String, Object>> allPayloads = new HashMap<>();
        for (Long qId : questionIds) {
            Map<String, Object> payload = buildAnswerPayload(qId);
            if (payload != null && !payload.isEmpty()) {
                allPayloads.put(qId, payload);
            }
        }
        return new Gson().toJson(allPayloads);
    }

    private void persistBackendReviewSnapshot() {
        if (sessionId == null) return;

        List<SessionQuestionContentResponse> orderedQuestions = new ArrayList<>();
        for (Long questionId : questionIds) {
            SessionQuestionContentResponse question = backendQuestionCache.get(questionId);
            if (question != null) {
                orderedQuestions.add(question);
            }
        }

        SharedPreferences prefs = getSharedPreferences(BACKEND_REVIEW_PREFS, MODE_PRIVATE);
        prefs.edit()
                .putLong(perUserKey(PREF_SESSION_PREFIX, examId), sessionId)
                .putString(perUserKey(PREF_QUESTION_IDS_PREFIX, examId), new Gson().toJson(questionIds))
                .putString(perUserKey(PREF_QUESTIONS_PREFIX, examId), new Gson().toJson(orderedQuestions))
                .putString(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId), buildAllAnswerPayloadsJson())
                .apply();
    }

    private void submitClientSessionToServerOrQueue() {
        int total = totalQuestions <= 0 ? Math.max(questionIds.size(), 1) : totalQuestions;
        int timeSpentSeconds = getElapsedSeconds();

        if (!offlineDownloadedSession && hasRemoteSession && sessionId != null) {
            ClientSubmitRequest resultBody = new ClientSubmitRequest(
                    null, null, total, timeSpentSeconds, buildClientSubmitAnswers());
            examApi.submitClientResult(sessionId, resultBody).enqueue(new Callback<ApiResponse<ExamSession>>() {
                @Override
                public void onResponse(Call<ApiResponse<ExamSession>> call, Response<ApiResponse<ExamSession>> response) {
                    if (isFinishing() || isDestroyed()) return;
                    if (response.isSuccessful() && response.body() != null
                            && response.body().isSuccess() && response.body().getData() != null) {
                        openResultWithServerScore(response.body().getData(), false);
                    } else {
                        enqueueOfflineAndOpenPendingResult();
                    }
                }

                @Override
                public void onFailure(Call<ApiResponse<ExamSession>> call, Throwable t) {
                    if (isFinishing() || isDestroyed()) return;
                    enqueueOfflineAndOpenPendingResult();
                }
            });
            return;
        }

        enqueueOfflineAndOpenPendingResult();
    }

    private void openResultWithServerScore(ExamSession result, boolean backendMode) {
        String answersJson = new Gson().toJson(selectedAnswers);
        String payloadsJson = buildAllAnswerPayloadsJson();
        getSharedPreferences(BACKEND_REVIEW_PREFS, MODE_PRIVATE)
                .edit()
                .putString(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId), payloadsJson)
                .apply();
        int resultTotal = result.getTotalQuestions() > 0 ? result.getTotalQuestions() : totalQuestions;
        int resultTime = result.getTimeSpentSeconds() > 0 ? result.getTimeSpentSeconds() : getElapsedSeconds();
        boolean scoreReleased = result.isScoreReleased();
        boolean answersReleased = result.isAnswersReleased();
        String resolvedVariantCode = result.getVariantCode() != null ? result.getVariantCode() : variantCode;
        long resolvedSessionId = result.getId() != null ? result.getId() : (sessionId != null ? sessionId : 0L);
        final boolean[] historySaveFailed = {false};

        if (scoreReleased) {
            ExamHistoryEntry historyEntry = new ExamHistoryEntry(
                    examId,
                    examTitle != null ? examTitle : result.getExamTitle(),
                    examSubject,
                    resultTotal,
                    result.getCorrectAnswers(),
                    result.getScorePercentage(),
                    resultTime,
                    answersJson);
            ExamHistoryRepository.getInstance().saveEntry(this, historyEntry, () -> historySaveFailed[0] = true);
            GamificationRepository.getInstance().recordExamCompleted(this, result.getCorrectAnswers(), resultTotal);
        }

        Intent intent = new Intent(ExamSessionActivity.this, ExamResultActivity.class);
        intent.putExtra("session_id", resolvedSessionId > 0L ? resolvedSessionId : System.currentTimeMillis());
        intent.putExtra("score", result.getScorePercentage());
        if (result.getRawScore() != null) {
            intent.putExtra("raw_score", result.getRawScore());
        }
        if (result.getMaxRawScore() != null) {
            intent.putExtra("max_raw_score", result.getMaxRawScore());
        }
        intent.putExtra("correct", result.getCorrectAnswers());
        intent.putExtra("total", resultTotal);
        intent.putExtra("time_spent", resultTime);
        intent.putExtra("exam_id", examId);
        intent.putExtra("exam_title", examTitle);
        intent.putExtra("exam_subject", examSubject != null ? examSubject : "");
        intent.putExtra("selected_answers_json", answersJson);
        intent.putExtra(ExamReviewActivity.EXTRA_ANSWER_PAYLOADS_JSON, payloadsJson);
        intent.putExtra("history_save_failed", historySaveFailed[0]);
        intent.putExtra("score_pending", false);
        intent.putExtra("score_released", scoreReleased);
        intent.putExtra("answers_released", answersReleased);
        intent.putExtra("result_policy", result.getResultPolicy());
        intent.putExtra("result_available_at", result.getResultAvailableAt());
        intent.putExtra("variant_code", resolvedVariantCode);
        intent.putExtra("has_remote_session", hasRemoteSession && resolvedSessionId > 0L);
        startActivity(intent);
        finish();
    }

    private void enqueueOfflineAndOpenPendingResult() {
        int total = totalQuestions <= 0 ? Math.max(questionIds.size(), 1) : totalQuestions;
        int timeSpentSeconds = getElapsedSeconds();
        String answersJson = new Gson().toJson(selectedAnswers);
        String payloadsJson = buildAllAnswerPayloadsJson();
        getSharedPreferences(BACKEND_REVIEW_PREFS, MODE_PRIVATE)
                .edit()
                .putString(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId), payloadsJson)
                .apply();

        OfflineExamSyncRepository.getInstance().enqueueResult(
                this,
                OfflineExamSyncRepository.item(
                        examId,
                        null,
                        null,
                        total,
                        timeSpentSeconds,
                        buildOfflineSyncAnswers()));

        Intent intent = new Intent(ExamSessionActivity.this, ExamResultActivity.class);
        intent.putExtra("session_id", sessionId != null ? sessionId : System.currentTimeMillis());
        intent.putExtra("score_pending", true);
        intent.putExtra("total", total);
        intent.putExtra("time_spent", timeSpentSeconds);
        intent.putExtra("exam_id", examId);
        intent.putExtra("exam_title", examTitle);
        intent.putExtra("exam_subject", examSubject != null ? examSubject : "");
        intent.putExtra("selected_answers_json", answersJson);
        intent.putExtra(ExamReviewActivity.EXTRA_ANSWER_PAYLOADS_JSON, payloadsJson);
        startActivity(intent);
        finish();
    }

    private Map<String, Object> buildAnswerPayload(Long qId) {
        Map<String, Boolean> tf = trueFalseAnswers.get(qId);
        if (tf != null && !tf.isEmpty()) {
            return new HashMap<>(tf);
        }
        Map<String, String> match = matchingAnswers.get(qId);
        if (match != null && !match.isEmpty()) {
            return new HashMap<>(match);
        }
        String sa = shortAnswers.get(qId);
        if (sa != null && !sa.trim().isEmpty()) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("value", sa.trim());
            return payload;
        }
        return null;
    }

    private List<ClientSubmitRequest.AnswerItem> buildClientSubmitAnswers() {
        List<ClientSubmitRequest.AnswerItem> answerItems = new ArrayList<>();
        for (int i = 0; i < questionIds.size(); i++) {
            Long qId = questionIds.get(i);
            answerItems.add(new ClientSubmitRequest.AnswerItem(
                    qId,
                    selectedAnswers.get(qId),
                    i + 1,
                    bookmarkedQuestions.contains(qId),
                    buildAnswerPayload(qId)));
        }
        return answerItems;
    }

    private List<OfflineExamSyncRepository.Answer> buildOfflineSyncAnswers() {
        List<OfflineExamSyncRepository.Answer> answers = new ArrayList<>();
        for (int i = 0; i < questionIds.size(); i++) {
            Long qId = questionIds.get(i);
            answers.add(OfflineExamSyncRepository.answer(
                    qId,
                    selectedAnswers.get(qId),
                    i + 1,
                    bookmarkedQuestions.contains(qId),
                    buildAnswerPayload(qId)));
        }
        return answers;
    }

    private int getElapsedSeconds() {
        if (sessionStartMillis <= 0) return 0;
        int elapsed = (int) ((System.currentTimeMillis() - sessionStartMillis) / 1000);
        return Math.max(elapsed, 0);
    }

    private void startTimer() {
        long initialMillis = remainingTimeMillis > 0L
                ? remainingTimeMillis
                : durationMinutes * 60 * 1000L;
        startTimer(initialMillis);
    }

    private void startTimer(long millis) {
        if (timer != null) {
            timer.cancel();
        }
        remainingTimeMillis = Math.max(0L, millis);
        timer = new CountDownTimer(remainingTimeMillis, 1000) {
            @Override
            public void onTick(long ms) {
                remainingTimeMillis = ms;
                int minutes = (int) (ms / 60000);
                int seconds = (int) ((ms % 60000) / 1000);
                binding.tvTimer.setText(String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds));

                // Turn timer red when < 5 minutes
                if (ms < 300000) {
                    binding.tvTimer.setBackgroundResource(R.drawable.bg_timer_red);
                    binding.tvTimer.setTextColor(ContextCompat.getColor(ExamSessionActivity.this, R.color.white));
                }
            }

            @Override
            public void onFinish() {
                remainingTimeMillis = 0L;
                binding.tvTimer.setText("00:00");
                Toast.makeText(ExamSessionActivity.this, "Hết giờ! Bài thi đang được nộp.", Toast.LENGTH_SHORT).show();
                submitExam();
            }
        }.start();
    }

    private void toggleBookmark() {
        Long qId = currentBackendQuestion != null && backendExamContent
                ? currentBackendQuestion.getId()
                : currentQuestion != null ? currentQuestion.getId() : null;
        if (qId == null) return;
        if (bookmarkedQuestions.contains(qId)) {
            bookmarkedQuestions.remove(qId);
            binding.btnBookmark.setColorFilter(
                    ContextCompat.getColor(this, R.color.text_secondary));
        } else {
            bookmarkedQuestions.add(qId);
            binding.btnBookmark.setColorFilter(
                    ContextCompat.getColor(this, R.color.warning));
        }
    }

    private void updateBookmarkIcon() {
        Long qId = currentBackendQuestion != null && backendExamContent
                ? currentBackendQuestion.getId()
                : currentQuestion != null ? currentQuestion.getId() : null;
        if (qId != null && bookmarkedQuestions.contains(qId)) {
            binding.btnBookmark.setColorFilter(
                    ContextCompat.getColor(this, R.color.warning));
        } else {
            binding.btnBookmark.setColorFilter(
                    ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void showQuestionGrid() {
        if (questionIds == null || questionIds.isEmpty() || totalQuestions <= 0) {
            showEmptyExamAndExit("Đề thi này hiện chưa có câu hỏi nào.");
            return;
        }
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_question_grid, null);

        int answered = 0;
        for (Long qId : questionIds) {
            if (selectedAnswers.containsKey(qId)) answered++;
        }

        android.widget.TextView tvAnswered = dialogView.findViewById(R.id.tvAnsweredCount);
        android.widget.TextView tvBookmarked = dialogView.findViewById(R.id.tvBookmarkedCount);
        tvAnswered.setText("Đã làm: " + answered + "/" + totalQuestions);
        tvBookmarked.setText("Đã đánh dấu: " + bookmarkedQuestions.size());

        RecyclerView rvGrid = dialogView.findViewById(R.id.rvQuestionGrid);
        rvGrid.setLayoutManager(new GridLayoutManager(this, 7));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .create();

        QuestionGridAdapter adapter = new QuestionGridAdapter(
                totalQuestions, questionIds, selectedAnswers, bookmarkedQuestions, currentIndex,
                position -> {
                    dialog.dismiss();
                    flushAllDirtyShortAnswers();
                    loadQuestion(position);
                }
        );
        rvGrid.setAdapter(adapter);

        dialogView.findViewById(R.id.btnSubmitFromGrid).setOnClickListener(v -> {
            dialog.dismiss();
            confirmSubmit();
        });

        dialog.show();
    }

    private void confirmExit() {
        new AlertDialog.Builder(this)
                .setTitle("Thoát bài thi")
                .setMessage("Bài thi chưa được nộp. Bạn muốn làm gì?")
                .setPositiveButton("Nộp và thoát", (d, w) -> submitExam())
                .setNegativeButton("Tiếp tục thi", null)
                .setNeutralButton("Thoát không nộp", (d, w) -> {
                    safeStopLockTask();
                    finish();
                })
                .show();
    }

    private void safeStopLockTask() {
        if (lockTaskStarted) {
            try {
                stopLockTask();
            } catch (Exception ignored) {}
            lockTaskStarted = false;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activeQuestionId != null && activeQuestionEnteredAtMillis <= 0L) {
            activeQuestionEnteredAtMillis = System.currentTimeMillis();
        }
        if (isProctoringActive() && !lockTaskStarted && !sessionSubmitted) {
            try {
                startLockTask();
                lockTaskStarted = true;
                lockTaskStartTimestamp = System.currentTimeMillis();
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        flushAllDirtyShortAnswers();
        flushActiveQuestionTime();
        activeQuestionEnteredAtMillis = 0L;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (submissionInProgress || sessionSubmitted) {
            return;
        }
        if (System.currentTimeMillis() - lockTaskStartTimestamp < 3000L) {
            return;
        }
        if (proctoringMonitor != null && proctoringMonitor.isProctoringActive() && !isFinishing()) {
            if (!hasFocus) {
                handleProctoringViolation(
                        ProctoringViolationType.FOCUS_LOST,
                        "Mất tiêu điểm cửa sổ thi"
                );
            }
        }
    }

    @Override
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode, android.content.res.Configuration newConfig) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig);
        if (submissionInProgress || sessionSubmitted) return;
        if (isInMultiWindowMode && proctoringMonitor != null && proctoringMonitor.isProctoringActive() && !isFinishing()) {
            handleProctoringViolation(
                    ProctoringViolationType.MULTI_WINDOW_DETECTED,
                    "Phát hiện mở đa cửa sổ chia đôi màn hình"
            );
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (submissionInProgress || sessionSubmitted) return;
        if (proctoringMonitor != null && proctoringMonitor.isProctoringActive() && !isFinishing()) {
            handleProctoringViolation(
                    ProctoringViolationType.APP_BACKGROUNDED,
                    "Rời khỏi ứng dụng khi đang làm bài thi"
            );
        }
    }

    private void handleProctoringViolation(ProctoringViolationType type, String reason) {
        if (proctoringMonitor == null) return;
        int count = proctoringMonitor.recordViolation(type, reason);
        if (hasRemoteSession && sessionId != null) {
            Map<String, Object> body = new HashMap<>();
            body.put("violationType", type.name());
            body.put("details", reason);
            body.put("violationCount", count);
            examApi.reportViolation(sessionId, body).enqueue(new Callback<ApiResponse<Map<String, Object>>>() {
                @Override public void onResponse(Call<ApiResponse<Map<String, Object>>> call, Response<ApiResponse<Map<String, Object>>> response) {}
                @Override public void onFailure(Call<ApiResponse<Map<String, Object>>> call, Throwable t) {}
            });
        }
        if (proctoringMonitor.shouldAutoSubmit()) {
            Toast.makeText(this, "Vi phạm giám sát quá số lần quy định (" + count + "/"
                    + ProctoringMonitor.MAX_VIOLATIONS + "). Hệ thống tự động thu bài!", Toast.LENGTH_LONG).show();
            submitExam();
        } else {
            Toast.makeText(this, "Cảnh báo vi phạm (" + count + "/"
                    + ProctoringMonitor.MAX_VIOLATIONS + "): " + reason, Toast.LENGTH_SHORT).show();
        }
    }

    public ProctoringMonitor getProctoringMonitor() {
        return proctoringMonitor;
    }

    public boolean isProctoringActive() {
        return proctoringMonitor != null && proctoringMonitor.isProctoringActive();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelPendingShortAnswerDebounce();
        safeStopLockTask();
        if (timer != null) timer.cancel();
        stopAudioPlayback();
        if (offlineExamRepository != null) {
            offlineExamRepository.clearDecryptedAudioCache(this, examId);
        }
    }
}
