package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.ExamApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.model.session.SessionAnswerKeysResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;

import retrofit2.Call;

public class SessionContentRepository {

    private final ExamApi api;

    public SessionContentRepository() {
        this(ApiClient.getClient().create(ExamApi.class));
    }

    public SessionContentRepository(ExamApi api) {
        this.api = api;
    }

    public interface RepositoryCallback<T> {
        void onSuccess(T data);
        void onError(SessionContentError error);
    }

    public static class SessionContentError {
        public enum Type {
            HTTP,
            SERVER,
            NETWORK
        }

        private final Type type;
        private final int statusCode;
        private final String code;
        private final String message;

        public SessionContentError(Type type, int statusCode, String code, String message) {
            this.type = type;
            this.statusCode = statusCode;
            this.code = code;
            this.message = message;
        }

        public Type getType() { return type; }
        public int getStatusCode() { return statusCode; }
        public String getCode() { return code; }
        public String getMessage() { return message; }
    }

    public void getQuestion(
            long sessionId,
            long questionId,
            RepositoryCallback<SessionQuestionContentResponse> callback
    ) {
        enqueue(api.getSessionQuestionContent(sessionId, questionId), callback);
    }

    public void getAnswerKeys(
            long sessionId,
            RepositoryCallback<SessionAnswerKeysResponse> callback
    ) {
        enqueue(api.getSessionAnswerKeys(sessionId), callback);
    }

    public void getSessionResult(
            long sessionId,
            RepositoryCallback<ExamSession> callback
    ) {
        enqueue(api.getSessionResult(sessionId), callback);
    }

    private <T> void enqueue(Call<ApiResponse<T>> call, RepositoryCallback<T> callback) {
        ApiCallHelper.enqueue(
                call,
                true,
                callback::onSuccess,
                SessionContentRepository::toError,
                callback::onError
        );
    }

    private static SessionContentError toError(
            ApiCallHelper.ErrorKind kind,
            int statusCode,
            String code,
            String message
    ) {
        SessionContentError.Type type = kind == ApiCallHelper.ErrorKind.NETWORK
                ? SessionContentError.Type.NETWORK
                : (kind == ApiCallHelper.ErrorKind.SERVER
                ? SessionContentError.Type.SERVER
                : SessionContentError.Type.HTTP);
        return new SessionContentError(type, statusCode, code, message);
    }
}
