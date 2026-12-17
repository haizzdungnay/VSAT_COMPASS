package com.example.v_sat_compass.ui.exam.session;

import android.os.Bundle;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.data.model.ClientSubmitRequest;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.data.repository.OfflineExamSyncRepository;
import com.example.v_sat_compass.util.SharedGson;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure state holder for {@link ExamSessionActivity}: tracks answers across all four V-SAT formats,
 * bookmarks, question caches, per-question elapsed time, submission payloads, and Bundle persistence.
 */
public class ExamSessionStateStore {

    private static final String TAG = "ExamSessionStateStore";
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

    private static final Type LONG_LIST_TYPE = new TypeToken<ArrayList<Long>>() {}.getType();
    private static final Type LONG_MAP_TYPE = new TypeToken<HashMap<Long, Long>>() {}.getType();
    private static final Type STRING_MAP_TYPE = new TypeToken<HashMap<Long, String>>() {}.getType();
    private static final Type TF_MAP_TYPE =
            new TypeToken<HashMap<Long, HashMap<String, Boolean>>>() {}.getType();
    private static final Type MATCH_MAP_TYPE =
            new TypeToken<HashMap<Long, HashMap<String, String>>>() {}.getType();
    private static final Type LONG_SET_TYPE = new TypeToken<HashSet<Long>>() {}.getType();
    private static final Type INT_MAP_TYPE = new TypeToken<HashMap<Long, Integer>>() {}.getType();

    private Long sessionId;
    private String variantCode;
    private int totalQuestions;
    private int currentIndex;
    private boolean hasRemoteSession;
    private boolean offlineDownloadedSession;
    private long sessionStartMillis;
    private long remainingTimeMillis = -1L;

    private final List<Long> questionIds = new ArrayList<>();
    private final Map<Long, Long> selectedAnswers = new HashMap<>();
    private final Map<Long, String> shortAnswers = new HashMap<>();
    private final Map<Long, Map<String, Boolean>> trueFalseAnswers = new HashMap<>();
    private final Map<Long, Map<String, String>> matchingAnswers = new HashMap<>();
    private final Set<Long> bookmarkedQuestions = new HashSet<>();
    private final Map<Long, Integer> questionTimeSpentSeconds = new HashMap<>();
    private final Map<Long, Question> questionCache = new HashMap<>();
    private final Map<Long, SessionQuestionContentResponse> backendQuestionCache = new HashMap<>();

    private ExamQuestionModel currentModel;
    private Long activeQuestionId;
    private long activeQuestionEnteredAtMillis;

    public Long getSessionId() { return sessionId; }
    public void setSessionId(@Nullable Long sessionId) { this.sessionId = sessionId; }
    public String getVariantCode() { return variantCode; }
    public void setVariantCode(@Nullable String variantCode) { this.variantCode = variantCode; }
    public int getTotalQuestions() { return totalQuestions; }
    public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }
    public int getCurrentIndex() { return currentIndex; }
    public void setCurrentIndex(int currentIndex) { this.currentIndex = currentIndex; }
    public boolean hasRemoteSession() { return hasRemoteSession; }
    public void setHasRemoteSession(boolean hasRemoteSession) { this.hasRemoteSession = hasRemoteSession; }
    public boolean isOfflineDownloadedSession() { return offlineDownloadedSession; }
    public void setOfflineDownloadedSession(boolean offlineDownloadedSession) { this.offlineDownloadedSession = offlineDownloadedSession; }
    public long getSessionStartMillis() { return sessionStartMillis; }
    public void setSessionStartMillis(long sessionStartMillis) { this.sessionStartMillis = sessionStartMillis; }
    public long getRemainingTimeMillis() { return remainingTimeMillis; }
    public void setRemainingTimeMillis(long remainingTimeMillis) { this.remainingTimeMillis = remainingTimeMillis; }

    @NonNull public List<Long> getQuestionIds() { return questionIds; }
    public void setQuestionIds(@Nullable List<Long> ids) {
        questionIds.clear();
        if (ids != null) questionIds.addAll(ids);
        totalQuestions = questionIds.size();
    }

    @NonNull public Map<Long, Long> getSelectedAnswers() { return selectedAnswers; }
    @NonNull public Map<Long, String> getShortAnswers() { return shortAnswers; }
    @NonNull public Map<Long, Map<String, Boolean>> getTrueFalseAnswers() { return trueFalseAnswers; }
    @NonNull public Map<Long, Map<String, String>> getMatchingAnswers() { return matchingAnswers; }
    @NonNull public Set<Long> getBookmarkedQuestions() { return bookmarkedQuestions; }
    @NonNull public Map<Long, Question> getQuestionCache() { return questionCache; }
    @NonNull public Map<Long, SessionQuestionContentResponse> getBackendQuestionCache() { return backendQuestionCache; }
    @Nullable public ExamQuestionModel getCurrentModel() { return currentModel; }
    public void setCurrentModel(@Nullable ExamQuestionModel currentModel) { this.currentModel = currentModel; }
    @Nullable public Long getCurrentQuestionId() { return currentModel != null ? currentModel.getId() : null; }

    public void selectSingleChoice(long questionId, @Nullable Long optionId) {
        selectedAnswers.put(questionId, optionId);
    }

    @NonNull
    public Map<String, Object> selectTrueFalse(
            long questionId,
            @Nullable Long optionId,
            @NonNull String propKey,
            boolean value
    ) {
        Map<String, Boolean> current = trueFalseAnswers.computeIfAbsent(questionId, k -> new HashMap<>());
        current.put(propKey, value);
        selectedAnswers.put(questionId, optionId);
        return new HashMap<>(current);
    }

    @NonNull
    public Map<String, Object> selectMatching(
            long questionId,
            @Nullable Long optionId,
            @NonNull String itemKey,
            @NonNull String choiceKey
    ) {
        Map<String, String> current = matchingAnswers.computeIfAbsent(questionId, k -> new HashMap<>());
        current.put(itemKey, choiceKey);
        selectedAnswers.put(questionId, optionId);
        return new HashMap<>(current);
    }

    public boolean toggleBookmark(long questionId) {
        if (bookmarkedQuestions.contains(questionId)) {
            bookmarkedQuestions.remove(questionId);
            return false;
        }
        bookmarkedQuestions.add(questionId);
        return true;
    }

    public boolean isBookmarked(@Nullable Long questionId) {
        return questionId != null && bookmarkedQuestions.contains(questionId);
    }

    public boolean isQuestionAnswered(long questionId) {
        if (selectedAnswers.containsKey(questionId)) {
            return true;
        }
        Map<String, Boolean> tf = trueFalseAnswers.get(questionId);
        if (tf != null && !tf.isEmpty()) {
            return true;
        }
        Map<String, String> match = matchingAnswers.get(questionId);
        if (match != null && !match.isEmpty()) {
            return true;
        }
        String sa = shortAnswers.get(questionId);
        return sa != null && !sa.trim().isEmpty();
    }

    public int countAnswered() {
        if (questionIds.isEmpty()) {
            return selectedAnswers.size();
        }
        int answered = 0;
        for (Long qId : questionIds) {
            if (qId != null && isQuestionAnswered(qId)) {
                answered++;
            }
        }
        return answered;
    }

    public void enterQuestion(@Nullable Long questionId) {
        enterQuestion(questionId, System.currentTimeMillis());
    }

    public void enterQuestion(@Nullable Long questionId, long nowMillis) {
        recordCurrentQuestionTime(nowMillis);
        activeQuestionId = questionId;
        activeQuestionEnteredAtMillis = nowMillis;
    }

    public void recordCurrentQuestionTime() {
        recordCurrentQuestionTime(System.currentTimeMillis());
    }

    public void recordCurrentQuestionTime(long nowMillis) {
        if (activeQuestionId != null && activeQuestionEnteredAtMillis > 0L) {
            long deltaMs = nowMillis - activeQuestionEnteredAtMillis;
            if (deltaMs >= 1000L) {
                int deltaSec = (int) (deltaMs / 1000L);
                int prev = questionTimeSpentSeconds.getOrDefault(activeQuestionId, 0);
                questionTimeSpentSeconds.put(activeQuestionId, prev + deltaSec);
                activeQuestionEnteredAtMillis = nowMillis;
            }
        }
    }

    public void resumeActiveQuestionTimer() {
        if (activeQuestionId != null && activeQuestionEnteredAtMillis <= 0L) {
            activeQuestionEnteredAtMillis = System.currentTimeMillis();
        }
    }

    public void pauseActiveQuestionTimer() {
        recordCurrentQuestionTime();
        activeQuestionEnteredAtMillis = 0L;
    }

    public int getQuestionTimeSpentSeconds(long questionId) {
        return Math.max(0, questionTimeSpentSeconds.getOrDefault(questionId, 0));
    }

    public int getElapsedSeconds() {
        return getElapsedSeconds(System.currentTimeMillis());
    }

    public int getElapsedSeconds(long nowMillis) {
        if (sessionStartMillis <= 0L) {
            return 0;
        }
        int elapsed = (int) ((nowMillis - sessionStartMillis) / 1000L);
        return Math.max(elapsed, 0);
    }

    @Nullable
    public Map<String, Object> buildAnswerPayload(long questionId, @Nullable String questionType) {
        if (ExamQuestionMapper.TYPE_TRUE_FALSE.equalsIgnoreCase(questionType)) {
            Map<String, Boolean> tf = trueFalseAnswers.get(questionId);
            return tf != null && !tf.isEmpty() ? new HashMap<>(tf) : null;
        }
        if (ExamQuestionMapper.TYPE_MATCHING.equalsIgnoreCase(questionType)) {
            Map<String, String> match = matchingAnswers.get(questionId);
            return match != null && !match.isEmpty() ? new HashMap<>(match) : null;
        }
        if (ExamQuestionMapper.isShortAnswerType(questionType)) {
            return ShortAnswerSyncHelper.buildPayload(shortAnswers.get(questionId));
        }
        return buildAnswerPayload(questionId);
    }

    @Nullable
    public Map<String, Object> buildAnswerPayload(long questionId) {
        Map<String, Boolean> tf = trueFalseAnswers.get(questionId);
        if (tf != null && !tf.isEmpty()) {
            return new HashMap<>(tf);
        }
        Map<String, String> match = matchingAnswers.get(questionId);
        if (match != null && !match.isEmpty()) {
            return new HashMap<>(match);
        }
        return ShortAnswerSyncHelper.buildPayload(shortAnswers.get(questionId));
    }

    @NonNull
    public Map<String, Object> buildSubmitAnswerBody(
            long questionId,
            @Nullable Long optionId,
            @Nullable Map<String, Object> payload
    ) {
        Map<String, Object> body = new HashMap<>();
        body.put("questionId", questionId);
        if (optionId != null) {
            body.put("selectedOptionId", optionId);
        }
        if (payload != null && !payload.isEmpty()) {
            body.put("answerPayload", payload);
        }
        body.put("isBookmarked", bookmarkedQuestions.contains(questionId));
        body.put("timeSpentSeconds", getQuestionTimeSpentSeconds(questionId));
        return body;
    }

    @NonNull
    public String buildSelectedAnswersJson() {
        return SharedGson.get().toJson(selectedAnswers);
    }

    @NonNull
    public String buildAllAnswerPayloadsJson() {
        Map<Long, Map<String, Object>> allPayloads = new HashMap<>();
        for (Long qId : questionIds) {
            if (qId == null) continue;
            Map<String, Object> payload = buildAnswerPayload(qId);
            if (payload != null && !payload.isEmpty()) {
                allPayloads.put(qId, payload);
            }
        }
        return SharedGson.get().toJson(allPayloads);
    }

    @NonNull
    public List<ClientSubmitRequest.AnswerItem> buildClientSubmitAnswers() {
        List<ClientSubmitRequest.AnswerItem> answerItems = new ArrayList<>(questionIds.size());
        for (int i = 0; i < questionIds.size(); i++) {
            Long qId = questionIds.get(i);
            answerItems.add(new ClientSubmitRequest.AnswerItem(
                    qId,
                    selectedAnswers.get(qId),
                    i + 1,
                    bookmarkedQuestions.contains(qId),
                    qId != null ? buildAnswerPayload(qId) : null));
        }
        return answerItems;
    }

    @NonNull
    public List<OfflineExamSyncRepository.Answer> buildOfflineSyncAnswers() {
        List<OfflineExamSyncRepository.Answer> answers = new ArrayList<>(questionIds.size());
        for (int i = 0; i < questionIds.size(); i++) {
            Long qId = questionIds.get(i);
            answers.add(OfflineExamSyncRepository.answer(
                    qId,
                    selectedAnswers.get(qId),
                    i + 1,
                    bookmarkedQuestions.contains(qId),
                    qId != null ? buildAnswerPayload(qId) : null));
        }
        return answers;
    }

    public void saveToBundle(@NonNull Bundle outState) {
        Gson gson = SharedGson.get();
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

    public boolean restoreFromBundle(
            @NonNull Bundle state,
            int defaultDurationMinutes,
            @NonNull ShortAnswerSyncHelper syncHelper
    ) {
        String qIdsJson = state.getString(STATE_QUESTION_IDS_JSON);
        if (qIdsJson == null || qIdsJson.isEmpty()) {
            return false;
        }
        Gson gson = SharedGson.get();
        try {
            List<Long> restoredIds = gson.fromJson(qIdsJson, LONG_LIST_TYPE);
            if (restoredIds == null || restoredIds.isEmpty()) {
                return false;
            }
            questionIds.clear();
            questionIds.addAll(restoredIds);

            remainingTimeMillis = state.getLong(
                    STATE_REMAINING_TIME_MS, defaultDurationMinutes * 60_000L);
            sessionStartMillis = state.getLong(STATE_SESSION_START_MS, System.currentTimeMillis());
            currentIndex = Math.max(0, Math.min(questionIds.size() - 1, state.getInt(STATE_CURRENT_INDEX, 0)));
            long restoredSessionId = state.getLong(STATE_SESSION_ID, -1L);
            sessionId = restoredSessionId > 0L ? restoredSessionId : null;
            hasRemoteSession = state.getBoolean(STATE_HAS_REMOTE_SESSION, false);
            offlineDownloadedSession = state.getBoolean(STATE_OFFLINE_DOWNLOADED, false);
            variantCode = state.getString(STATE_VARIANT_CODE);
            totalQuestions = state.getInt(STATE_TOTAL_QUESTIONS, questionIds.size());

            restoreMap(gson, state.getString(STATE_SELECTED_ANSWERS_JSON), LONG_MAP_TYPE, selectedAnswers);
            restoreMap(gson, state.getString(STATE_SHORT_ANSWERS_JSON), STRING_MAP_TYPE, shortAnswers);
            syncHelper.sanitizeRestoredState(shortAnswers, selectedAnswers);
            restoreMap(gson, state.getString(STATE_TF_ANSWERS_JSON), TF_MAP_TYPE, trueFalseAnswers);
            restoreMap(gson, state.getString(STATE_MATCHING_ANSWERS_JSON), MATCH_MAP_TYPE, matchingAnswers);
            String bmJson = state.getString(STATE_BOOKMARKS_JSON);
            if (bmJson != null) {
                Set<Long> restoredBookmarks = gson.fromJson(bmJson, LONG_SET_TYPE);
                if (restoredBookmarks != null) {
                    bookmarkedQuestions.addAll(restoredBookmarks);
                }
            }
            restoreMap(gson, state.getString(STATE_QUESTION_TIMES_JSON), INT_MAP_TYPE, questionTimeSpentSeconds);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "restoreFromBundle() failed to parse saved session state", e);
            return false;
        }
    }

    private static <K, V> void restoreMap(
            Gson gson,
            @Nullable String json,
            Type type,
            Map<K, V> target
    ) {
        if (json == null || json.isEmpty()) {
            return;
        }
        Map<K, V> parsed = gson.fromJson(json, type);
        if (parsed != null) {
            target.putAll(parsed);
        }
    }
}
