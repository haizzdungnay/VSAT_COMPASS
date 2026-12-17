package com.example.v_sat_compass.data.api;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.AuthResponse;
import com.example.v_sat_compass.data.model.LoginRequest;
import com.example.v_sat_compass.data.model.RegisterRequest;
import com.example.v_sat_compass.data.model.UpdateProfileRequest;
import com.example.v_sat_compass.data.model.UserProfile;

import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.HTTP;
import retrofit2.http.POST;
import retrofit2.http.PUT;

public interface AuthApi {

    @POST("auth/login")
    Call<ApiResponse<AuthResponse>> login(@Body LoginRequest request);

    @POST("auth/register")
    Call<ApiResponse<AuthResponse>> register(@Body RegisterRequest request);

    @POST("auth/refresh")
    Call<ApiResponse<AuthResponse>> refreshToken(@Body Map<String, String> body);

    @POST("auth/logout")
    Call<ApiResponse<Void>> logout(@Body Map<String, String> body);

    @GET("auth/me")
    Call<ApiResponse<UserProfile>> getMe();

    @PUT("auth/me")
    Call<ApiResponse<UserProfile>> updateProfile(@Body UpdateProfileRequest request);

    @PUT("auth/me/password")
    Call<ApiResponse<Void>> changePassword(@Body Map<String, String> body);

    // ── AUTH-1 commercial lifecycle ─────────────────────────────────────────

    @POST("auth/forgot-password")
    Call<ApiResponse<Void>> forgotPassword(@Body Map<String, String> body);

    @POST("auth/reset-password")
    Call<ApiResponse<Void>> resetPassword(@Body Map<String, String> body);

    @POST("auth/verify-email/send")
    Call<ApiResponse<Void>> sendVerifyEmail();

    @POST("auth/verify-email/confirm")
    Call<ApiResponse<UserProfile>> confirmVerifyEmail(@Body Map<String, String> body);

    @POST("auth/google")
    Call<ApiResponse<AuthResponse>> loginWithGoogle(@Body Map<String, String> body);

    @HTTP(method = "DELETE", path = "auth/me", hasBody = true)
    Call<ApiResponse<Void>> deleteMyAccount(@Body Map<String, String> body);
}
