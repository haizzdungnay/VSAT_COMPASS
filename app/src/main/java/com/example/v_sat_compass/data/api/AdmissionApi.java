package com.example.v_sat_compass.data.api;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.admission.AdmissionPredictionResponse;
import com.example.v_sat_compass.data.model.admission.UniversityResponse;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;

public interface AdmissionApi {

    @GET("admissions/universities")
    Call<ApiResponse<List<UniversityResponse>>> getUniversities();

    @GET("admissions/subject-combos")
    Call<ApiResponse<List<String>>> getSubjectCombos();

    @POST("admissions/predict")
    Call<ApiResponse<AdmissionPredictionResponse>> predict(
            @Body Map<String, Object> body
    );
}
