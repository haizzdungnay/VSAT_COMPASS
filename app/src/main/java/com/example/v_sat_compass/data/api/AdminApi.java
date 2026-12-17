package com.example.v_sat_compass.data.api;

import com.example.v_sat_compass.data.model.AdminStats;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.UserItem;
import com.example.v_sat_compass.data.model.admin.AdminExamAddQuestionRequest;
import com.example.v_sat_compass.data.model.admin.AdminExamCreateRequest;
import com.example.v_sat_compass.data.model.admin.AdminExamReorderQuestionsRequest;
import com.example.v_sat_compass.data.model.admin.AdminExamResponse;
import com.example.v_sat_compass.data.model.admin.AdminExamSummaryResponse;
import com.example.v_sat_compass.data.model.admin.AdminExamUpdateRequest;
import com.example.v_sat_compass.data.model.admin.PageResponse;

import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

/**
 * API for CONTENT_ADMIN and SUPER_ADMIN.
 * Base URL already includes /api/v1/.
 */
public interface AdminApi {

    @GET("admin/stats")
    Call<ApiResponse<AdminStats>> getDashboardStats();

    @GET("admin/exams")
    Call<ApiResponse<PageResponse<AdminExamSummaryResponse>>> listAdminExams(
            @Query("status") String status,
            @Query("subjectId") Long subjectId,
            @Query("page") int page,
            @Query("size") int size
    );

    @GET("admin/exams/{id}")
    Call<ApiResponse<AdminExamResponse>> getAdminExam(@Path("id") Long id);

    @POST("admin/exams")
    Call<ApiResponse<AdminExamResponse>> createAdminExam(@Body AdminExamCreateRequest request);

    @PUT("admin/exams/{id}")
    Call<ApiResponse<AdminExamResponse>> updateAdminExam(
            @Path("id") Long id,
            @Body AdminExamUpdateRequest request
    );

    @DELETE("admin/exams/{examId}")
    Call<ApiResponse<Void>> discardDraftExam(@Path("examId") Long examId);

    @POST("admin/exams/{examId}/questions")
    Call<ApiResponse<AdminExamResponse>> addQuestionToExam(
            @Path("examId") Long examId,
            @Body AdminExamAddQuestionRequest request
    );

    @DELETE("admin/exams/{examId}/questions/{questionId}")
    Call<ApiResponse<AdminExamResponse>> removeQuestionFromExam(
            @Path("examId") Long examId,
            @Path("questionId") Long questionId
    );

    @PUT("admin/exams/{examId}/questions/reorder")
    Call<ApiResponse<AdminExamResponse>> reorderExamQuestions(
            @Path("examId") Long examId,
            @Body AdminExamReorderQuestionsRequest request
    );

    @POST("admin/exams/{examId}/submit-review")
    Call<ApiResponse<AdminExamResponse>> submitExamForReview(@Path("examId") Long examId);

    @POST("admin/exams/{examId}/publish")
    Call<ApiResponse<AdminExamResponse>> publishAdminExam(@Path("examId") Long examId);

    @POST("admin/exams/{examId}/hide")
    Call<ApiResponse<AdminExamResponse>> hideAdminExam(@Path("examId") Long examId);

    @POST("admin/exams/{examId}/archive")
    Call<ApiResponse<AdminExamResponse>> archiveAdminExam(@Path("examId") Long examId);

    @POST("admin/exams/{examId}/reject-review")
    Call<ApiResponse<AdminExamResponse>> rejectExamReview(@Path("examId") Long examId);

    @POST("admin/exams/{examId}/return-to-draft")
    Call<ApiResponse<AdminExamResponse>> returnExamToDraft(@Path("examId") Long examId);

    @GET("admin/users")
    Call<ApiResponse<PageResponse<UserItem>>> getUsers(
            @Query("role") String role,
            @Query("status") String status,
            @Query("keyword") String keyword,
            @Query("page") int page,
            @Query("size") int size
    );

    @PATCH("admin/users/{id}/role")
    Call<ApiResponse<Void>> updateUserRole(
            @Path("id") Long userId,
            @Body Map<String, String> body
    );

    @PATCH("admin/users/{id}/lock")
    Call<ApiResponse<Void>> lockUser(@Path("id") Long userId);

    @PATCH("admin/users/{id}/unlock")
    Call<ApiResponse<Void>> unlockUser(@Path("id") Long userId);
}
