package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.AdminApi;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.admin.AdminExamAddQuestionRequest;
import com.example.v_sat_compass.data.model.admin.AdminExamCreateRequest;
import com.example.v_sat_compass.data.model.admin.AdminExamReorderQuestionsRequest;
import com.example.v_sat_compass.data.model.admin.AdminExamResponse;
import com.example.v_sat_compass.data.model.admin.AdminExamSummaryResponse;
import com.example.v_sat_compass.data.model.admin.AdminExamUpdateRequest;
import com.example.v_sat_compass.data.model.admin.PageResponse;

import retrofit2.Call;

public class AdminExamRepository {

    private final AdminApi adminApi;

    public AdminExamRepository() {
        this(ApiClient.getClient().create(AdminApi.class));
    }

    public AdminExamRepository(AdminApi adminApi) {
        this.adminApi = adminApi;
    }

    public interface RepositoryCallback<T> {
        void onSuccess(T data);
        void onError(AdminExamError error);
    }

    public static class AdminExamError {
        public enum Type {
            HTTP,
            SERVER,
            NETWORK
        }

        private final Type type;
        private final int statusCode;
        private final String code;
        private final String message;

        public AdminExamError(Type type, int statusCode, String code, String message) {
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

    public void listExams(
            String status,
            Long subjectId,
            int page,
            int size,
            RepositoryCallback<PageResponse<AdminExamSummaryResponse>> callback
    ) {
        enqueue(adminApi.listAdminExams(status, subjectId, page, size), callback);
    }

    public void getExam(Long id, RepositoryCallback<AdminExamResponse> callback) {
        enqueue(adminApi.getAdminExam(id), callback);
    }

    public void createExam(
            AdminExamCreateRequest request,
            RepositoryCallback<AdminExamResponse> callback
    ) {
        enqueue(adminApi.createAdminExam(request), callback);
    }

    public void updateExam(
            Long id,
            AdminExamUpdateRequest request,
            RepositoryCallback<AdminExamResponse> callback
    ) {
        enqueue(adminApi.updateAdminExam(id, request), callback);
    }

    public void discardDraftExam(Long examId, RepositoryCallback<Void> callback) {
        enqueue(adminApi.discardDraftExam(examId), callback);
    }

    public void addQuestion(
            Long examId,
            AdminExamAddQuestionRequest request,
            RepositoryCallback<AdminExamResponse> callback
    ) {
        enqueue(adminApi.addQuestionToExam(examId, request), callback);
    }

    public void removeQuestion(
            Long examId,
            Long questionId,
            RepositoryCallback<AdminExamResponse> callback
    ) {
        enqueue(adminApi.removeQuestionFromExam(examId, questionId), callback);
    }

    public void reorderQuestions(
            Long examId,
            AdminExamReorderQuestionsRequest request,
            RepositoryCallback<AdminExamResponse> callback
    ) {
        enqueue(adminApi.reorderExamQuestions(examId, request), callback);
    }

    public void submitForReview(Long examId, RepositoryCallback<AdminExamResponse> callback) {
        enqueue(adminApi.submitExamForReview(examId), callback);
    }

    public void publish(Long examId, RepositoryCallback<AdminExamResponse> callback) {
        enqueue(adminApi.publishAdminExam(examId), callback);
    }

    public void hide(Long examId, RepositoryCallback<AdminExamResponse> callback) {
        enqueue(adminApi.hideAdminExam(examId), callback);
    }

    public void archive(Long examId, RepositoryCallback<AdminExamResponse> callback) {
        enqueue(adminApi.archiveAdminExam(examId), callback);
    }

    public void rejectReview(Long examId, RepositoryCallback<AdminExamResponse> callback) {
        enqueue(adminApi.rejectExamReview(examId), callback);
    }

    public void returnToDraft(Long examId, RepositoryCallback<AdminExamResponse> callback) {
        enqueue(adminApi.returnExamToDraft(examId), callback);
    }

    private <T> void enqueue(Call<ApiResponse<T>> call, RepositoryCallback<T> callback) {
        ApiCallHelper.enqueue(
                call,
                false,
                callback::onSuccess,
                AdminExamRepository::toError,
                callback::onError
        );
    }

    private static AdminExamError toError(
            ApiCallHelper.ErrorKind kind,
            int statusCode,
            String code,
            String message
    ) {
        AdminExamError.Type type = kind == ApiCallHelper.ErrorKind.NETWORK
                ? AdminExamError.Type.NETWORK
                : (kind == ApiCallHelper.ErrorKind.SERVER
                ? AdminExamError.Type.SERVER
                : AdminExamError.Type.HTTP);
        return new AdminExamError(type, statusCode, code, message);
    }
}
