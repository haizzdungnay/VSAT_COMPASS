package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.util.SharedGson;
import com.example.v_sat_compass.util.UserRoleHelper;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unified SharedPreferences persistence for per-user backend exam review snapshots
 * shared between {@link ExamSessionActivity} and {@link ExamReviewActivity}.
 */
public final class BackendReviewSnapshotStore {

    private static final String TAG = "BackendReviewSnapshot";
    private static final String PREFS_NAME = "vsat_backend_review";
    private static final String PREF_SESSION_PREFIX = "session_id_";
    private static final String PREF_QUESTION_IDS_PREFIX = "question_ids_";
    private static final String PREF_QUESTIONS_PREFIX = "questions_";
    private static final String PREF_ANSWER_PAYLOADS_PREFIX = "answer_payloads_";

    private static final Type LONG_LIST_TYPE =
            new TypeToken<ArrayList<Long>>() {}.getType();
    private static final Type QUESTION_LIST_TYPE =
            new TypeToken<ArrayList<SessionQuestionContentResponse>>() {}.getType();
    private static final Type SELECTED_ANSWERS_TYPE =
            new TypeToken<HashMap<Long, Long>>() {}.getType();
    private static final Type ANSWER_PAYLOADS_TYPE =
            new TypeToken<HashMap<Long, Map<String, Object>>>() {}.getType();

    private BackendReviewSnapshotStore() {}

    public static final class Snapshot {
        private final long sessionId;
        private final List<Long> questionIds;
        private final Map<Long, SessionQuestionContentResponse> questionsById;

        Snapshot(
                long sessionId,
                List<Long> questionIds,
                Map<Long, SessionQuestionContentResponse> questionsById
        ) {
            this.sessionId = sessionId;
            this.questionIds = questionIds;
            this.questionsById = questionsById;
        }

        public long getSessionId() { return sessionId; }
        @NonNull public List<Long> getQuestionIds() { return questionIds; }
        @NonNull public Map<Long, SessionQuestionContentResponse> getQuestionsById() {
            return questionsById;
        }
    }

    /**
     * Builds a per-user preference key so cached backend session/question snapshots
     * never leak across accounts on the same device.
     */
    @NonNull
    public static String perUserKey(@NonNull String prefix, long examId) {
        return prefix + UserRoleHelper.getUserId() + "_" + examId;
    }

    public static void saveSnapshot(
            @NonNull Context context,
            long examId,
            long sessionId,
            @NonNull List<Long> questionIds,
            @NonNull Map<Long, SessionQuestionContentResponse> questionCache,
            @NonNull String answerPayloadsJson
    ) {
        List<SessionQuestionContentResponse> orderedQuestions = new ArrayList<>();
        for (Long questionId : questionIds) {
            SessionQuestionContentResponse question = questionCache.get(questionId);
            if (question != null) {
                orderedQuestions.add(question);
            }
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putLong(perUserKey(PREF_SESSION_PREFIX, examId), sessionId)
                .putString(perUserKey(PREF_QUESTION_IDS_PREFIX, examId), SharedGson.get().toJson(questionIds))
                .putString(perUserKey(PREF_QUESTIONS_PREFIX, examId), SharedGson.get().toJson(orderedQuestions))
                .putString(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId), answerPayloadsJson)
                .apply();
    }

    public static void saveAnswerPayloads(
            @NonNull Context context,
            long examId,
            @NonNull String answerPayloadsJson
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId), answerPayloadsJson)
                .apply();
    }

    @Nullable
    public static String loadAnswerPayloadsJson(@NonNull Context context, long examId) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId), null);
    }

    @Nullable
    public static Snapshot loadSnapshot(@NonNull Context context, long examId) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long sessionId = prefs.getLong(perUserKey(PREF_SESSION_PREFIX, examId), 0L);
        if (sessionId == 0L) {
            return null;
        }
        String questionIdsJson = prefs.getString(perUserKey(PREF_QUESTION_IDS_PREFIX, examId), null);
        String questionsJson = prefs.getString(perUserKey(PREF_QUESTIONS_PREFIX, examId), null);

        List<Long> questionIds = new ArrayList<>();
        Map<Long, SessionQuestionContentResponse> questionsById = new HashMap<>();

        try {
            if (questionIdsJson != null && !questionIdsJson.isEmpty()) {
                List<Long> parsedIds = SharedGson.get().fromJson(questionIdsJson, LONG_LIST_TYPE);
                if (parsedIds != null) {
                    questionIds.addAll(parsedIds);
                }
            }
            if (questionsJson != null && !questionsJson.isEmpty()) {
                List<SessionQuestionContentResponse> parsedQuestions =
                        SharedGson.get().fromJson(questionsJson, QUESTION_LIST_TYPE);
                if (parsedQuestions != null) {
                    for (SessionQuestionContentResponse question : parsedQuestions) {
                        if (question == null) continue;
                        Long questionId = question.getId();
                        if (!questionIds.contains(questionId)) {
                            questionIds.add(questionId);
                        }
                        questionsById.put(questionId, question);
                    }
                }
            }
            if (questionIds.isEmpty()) {
                return null;
            }
            return new Snapshot(sessionId, questionIds, questionsById);
        } catch (JsonSyntaxException e) {
            Log.w(TAG, "loadSnapshot() failed to parse cached backend questions", e);
            return null;
        }
    }

    public static void clearSnapshot(@NonNull Context context, long examId) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .remove(perUserKey(PREF_SESSION_PREFIX, examId))
                .remove(perUserKey(PREF_QUESTION_IDS_PREFIX, examId))
                .remove(perUserKey(PREF_QUESTIONS_PREFIX, examId))
                .remove(perUserKey(PREF_ANSWER_PAYLOADS_PREFIX, examId))
                .apply();
    }

    @NonNull
    public static Map<Long, Long> parseSelectedAnswersJson(@Nullable String json) {
        if (json == null || json.trim().isEmpty()) {
            return new HashMap<>();
        }
        try {
            Map<Long, Long> parsed = SharedGson.get().fromJson(json, SELECTED_ANSWERS_TYPE);
            return parsed != null ? parsed : new HashMap<>();
        } catch (JsonSyntaxException e) {
            Log.w(TAG, "parseSelectedAnswersJson() failed to parse selectedAnswers JSON", e);
            return new HashMap<>();
        }
    }

    @NonNull
    public static Map<Long, Map<String, Object>> parseAnswerPayloadsJson(
            @NonNull Context context,
            long examId,
            @Nullable String intentJson
    ) {
        String json = (intentJson != null && !intentJson.trim().isEmpty())
                ? intentJson
                : loadAnswerPayloadsJson(context, examId);
        if (json == null || json.trim().isEmpty()) {
            return new HashMap<>();
        }
        try {
            Map<Long, Map<String, Object>> parsed = SharedGson.get().fromJson(json, ANSWER_PAYLOADS_TYPE);
            return parsed != null ? parsed : new HashMap<>();
        } catch (JsonSyntaxException e) {
            Log.w(TAG, "parseAnswerPayloadsJson() failed to parse answerPayloads JSON", e);
            return new HashMap<>();
        }
    }
}
