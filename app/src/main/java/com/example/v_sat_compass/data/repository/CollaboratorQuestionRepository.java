package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.CollaboratorQuestionApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.admin.PageResponse;
import com.example.v_sat_compass.data.model.enums.QuestionStatus;
import com.example.v_sat_compass.data.model.question.CreateQuestionRequest;
import com.example.v_sat_compass.data.model.question.QuestionListItemResponse;
import com.example.v_sat_compass.data.model.question.QuestionResponse;
import com.example.v_sat_compass.data.model.question.UpdateQuestionRequest;

import retrofit2.Call;

public class CollaboratorQuestionRepository {

    private final CollaboratorQuestionApi api;

    public CollaboratorQuestionRepository() {
        this(ApiClient.getClient().create(CollaboratorQuestionApi.class));
    }

    public CollaboratorQuestionRepository(CollaboratorQuestionApi api) {
        this.api = api;
    }

    public interface RepositoryCallback<T> {
        void onSuccess(T data);
        void onError(CollaboratorQuestionError error);
    }

    public static class CollaboratorQuestionError {
        public enum Type {
            HTTP,
            SERVER,
            NETWORK
        }

        private final Type type;
        private final int statusCode;
        private final String code;
        private final String message;

        public CollaboratorQuestionError(Type type, int statusCode, String code, String message) {
            this.type = type;
            this.statusCode = statusCode;
            this.code = code;
            this.message = message;
        }

        public Type getType() {
            return type;
        }

        public int getStatusCode() {
            return statusCode;
        }

        public String getCode() {
            return code;
        }

        public String getMessage() {
            return message;
        }
    }

    public void createQuestion(
            CreateQuestionRequest request,
            RepositoryCallback<QuestionResponse> callback
    ) {
        enqueue(api.create(request), callback);
    }

    public void listMyQuestions(
            QuestionStatus status,
            int page,
            int size,
            RepositoryCallback<PageResponse<QuestionListItemResponse>> callback
    ) {
        enqueue(api.list(status, page, size), callback);
    }

    public void getQuestion(Long id, RepositoryCallback<QuestionResponse> callback) {
        enqueue(api.getById(id), callback);
    }

    public void updateQuestion(
            Long id,
            UpdateQuestionRequest request,
            RepositoryCallback<QuestionResponse> callback
    ) {
        enqueue(api.update(id, request), callback);
    }

    public void submitForReview(Long id, RepositoryCallback<QuestionResponse> callback) {
        enqueue(api.submitForReview(id), callback);
    }

    private <T> void enqueue(Call<ApiResponse<T>> call, RepositoryCallback<T> callback) {
        ApiCallHelper.enqueue(
                call,
                false,
                callback::onSuccess,
                CollaboratorQuestionRepository::toError,
                callback::onError
        );
    }

    private static CollaboratorQuestionError toError(
            ApiCallHelper.ErrorKind kind,
            int statusCode,
            String code,
            String message
    ) {
        CollaboratorQuestionError.Type type = kind == ApiCallHelper.ErrorKind.NETWORK
                ? CollaboratorQuestionError.Type.NETWORK
                : (kind == ApiCallHelper.ErrorKind.SERVER
                ? CollaboratorQuestionError.Type.SERVER
                : CollaboratorQuestionError.Type.HTTP);
        return new CollaboratorQuestionError(type, statusCode, code, message);
    }
}
