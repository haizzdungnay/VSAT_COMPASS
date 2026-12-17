package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.ExamApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.ClientSubmitRequest;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.session.AudioPlayResponse;

import java.util.Collections;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Repository wrapping live exam session endpoints on {@link ExamApi} so exam UI classes
 * do not depend directly on {@link ApiClient}.
 */
public class ExamSessionRepository {

    private final ExamApi api;

    public ExamSessionRepository() {
        this(ApiClient.getClient().create(ExamApi.class));
    }

    public ExamSessionRepository(ExamApi api) {
        this.api = api;
    }

    public interface SessionCallback<T> {
        void onSuccess(T data);
        void onError(SessionError error);
    }

    public static final class SessionError {
        public enum Type {
            HTTP,
            SERVER,
            NETWORK
        }

        private final Type type;
        private final int statusCode;
        private final String code;
        private final String message;

        public SessionError(Type type, int statusCode, String code, String message) {
            this.type = type;
            this.statusCode = statusCode;
            this.code = code;
            this.message = message;
        }

        public Type getType() { return type; }
        public int getStatusCode() { return statusCode; }
        public String getCode() { return code; }
        public String getMessage() { return message; }
        public boolean isNetworkError() { return type == Type.NETWORK; }
        public boolean hasStatusCode(int expected) { return statusCode == expected; }
    }

    public void startSession(long examId, SessionCallback<ExamSession> callback) {
        enqueue(api.startSession(Collections.singletonMap("examId", examId)), true, callback);
    }

    public void getSessionQuestion(
            long sessionId,
            long questionId,
            SessionCallback<Question> callback
    ) {
        enqueue(api.getSessionQuestion(sessionId, questionId), true, callback);
    }

    public void saveAnswer(
            long sessionId,
            Map<String, Object> body,
            SessionCallback<Void> callback
    ) {
        enqueue(api.submitAnswer(sessionId, body), false, callback);
    }

    public void submitSession(long sessionId, SessionCallback<ExamSession> callback) {
        enqueue(api.submitSession(sessionId), true, callback);
    }

    public void submitClientResult(
            long sessionId,
            ClientSubmitRequest request,
            SessionCallback<ExamSession> callback
    ) {
        enqueue(api.submitClientResult(sessionId, request), true, callback);
    }

    public void getAudioPlays(long sessionId, SessionCallback<Map<String, Integer>> callback) {
        enqueue(api.getAudioPlayCounts(sessionId), true, callback);
    }

    public void recordAudioPlay(
            long sessionId,
            String audioKey,
            SessionCallback<AudioPlayResponse> callback
    ) {
        enqueue(
                api.recordAudioPlay(sessionId, Collections.singletonMap("audioKey", audioKey)),
                true,
                callback
        );
    }

    public void reportViolation(long sessionId, Map<String, Object> body) {
        api.reportViolation(sessionId, body).enqueue(new Callback<ApiResponse<Map<String, Object>>>() {
            @Override
            public void onResponse(
                    Call<ApiResponse<Map<String, Object>>> call,
                    Response<ApiResponse<Map<String, Object>>> response
            ) {
                // Best-effort proctoring telemetry; server records violations asynchronously.
            }

            @Override
            public void onFailure(Call<ApiResponse<Map<String, Object>>> call, Throwable t) {
                // Proctoring violation count is still enforced locally via ProctoringMonitor.
            }
        });
    }

    private <T> void enqueue(
            Call<ApiResponse<T>> call,
            boolean requireNonNullData,
            SessionCallback<T> callback
    ) {
        ApiCallHelper.enqueue(
                call,
                requireNonNullData,
                callback::onSuccess,
                ExamSessionRepository::toError,
                callback::onError
        );
    }

    private static SessionError toError(
            ApiCallHelper.ErrorKind kind,
            int statusCode,
            String code,
            String message
    ) {
        SessionError.Type type = kind == ApiCallHelper.ErrorKind.NETWORK
                ? SessionError.Type.NETWORK
                : (kind == ApiCallHelper.ErrorKind.SERVER
                ? SessionError.Type.SERVER
                : SessionError.Type.HTTP);
        return new SessionError(type, statusCode, code, message);
    }
}
