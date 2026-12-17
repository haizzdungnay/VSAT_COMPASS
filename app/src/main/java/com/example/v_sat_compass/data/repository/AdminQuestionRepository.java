package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.AdminQuestionApi;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.admin.AdminReviewActionRequest;
import com.example.v_sat_compass.data.model.admin.PageResponse;
import com.example.v_sat_compass.data.model.admin.QuestionPickerItemResponse;
import com.example.v_sat_compass.data.model.enums.QuestionStatus;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.question.QuestionListItemResponse;
import com.example.v_sat_compass.data.model.question.QuestionResponse;

import retrofit2.Call;

public class AdminQuestionRepository {

    private final AdminQuestionApi api;

    public AdminQuestionRepository() {
        this(ApiClient.getClient().create(AdminQuestionApi.class));
    }

    public AdminQuestionRepository(AdminQuestionApi api) {
        this.api = api;
    }

    public interface RepositoryCallback<T> {
        void onSuccess(T data);
        void onError(AdminQuestionError error);
    }

    public static class AdminQuestionError {
        public enum Type {
            HTTP,
            SERVER,
            NETWORK
        }

        private final Type type;
        private final int statusCode;
        private final String code;
        private final String message;

        public AdminQuestionError(Type type, int statusCode, String code, String message) {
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

    public void getReviewQueue(
            QuestionStatus status,
            int page,
            int size,
            RepositoryCallback<PageResponse<QuestionListItemResponse>> callback
    ) {
        enqueue(api.getReviewQueue(status, page, size), callback);
    }

    public void getPickerQueue(
            QuestionStatus status,
            Long subjectId,
            Long topicId,
            QuestionType questionType,
            String q,
            int page,
            int size,
            RepositoryCallback<PageResponse<QuestionPickerItemResponse>> callback
    ) {
        enqueue(api.getPickerQueue(status, subjectId, topicId, questionType, q, page, size),
                callback);
    }

    public void getQuestionDetail(Long id, RepositoryCallback<QuestionResponse> callback) {
        enqueue(api.getQuestionDetail(id), callback);
    }

    public void approve(
            Long id,
            String comment,
            RepositoryCallback<QuestionResponse> callback
    ) {
        enqueue(api.approveQuestion(id, new AdminReviewActionRequest(comment)), callback);
    }

    public void requestRevision(
            Long id,
            String comment,
            RepositoryCallback<QuestionResponse> callback
    ) {
        enqueue(api.requestRevision(id, new AdminReviewActionRequest(comment)), callback);
    }

    public void reject(
            Long id,
            String comment,
            RepositoryCallback<QuestionResponse> callback
    ) {
        enqueue(api.rejectQuestion(id, new AdminReviewActionRequest(comment)), callback);
    }

    private <T> void enqueue(Call<ApiResponse<T>> call, RepositoryCallback<T> callback) {
        ApiCallHelper.enqueue(
                call,
                true,
                callback::onSuccess,
                AdminQuestionRepository::toError,
                callback::onError
        );
    }

    private static AdminQuestionError toError(
            ApiCallHelper.ErrorKind kind,
            int statusCode,
            String code,
            String message
    ) {
        AdminQuestionError.Type type = kind == ApiCallHelper.ErrorKind.NETWORK
                ? AdminQuestionError.Type.NETWORK
                : (kind == ApiCallHelper.ErrorKind.SERVER
                ? AdminQuestionError.Type.SERVER
                : AdminQuestionError.Type.HTTP);
        return new AdminQuestionError(type, statusCode, code, message);
    }
}
