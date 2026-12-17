package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.AdmissionApi;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.admission.AdmissionPredictionResponse;
import com.example.v_sat_compass.data.model.admission.UniversityResponse;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Repository wrapping {@link AdmissionApi} for university admission prediction metadata and scoring.
 */
public class AdmissionRepository {

    private final AdmissionApi api;

    public AdmissionRepository() {
        this(ApiClient.getClient().create(AdmissionApi.class));
    }

    public AdmissionRepository(AdmissionApi api) {
        this.api = api;
    }

    public interface AdmissionCallback<T> {
        void onSuccess(T data);
        void onError(String message);
    }

    public void getSubjectCombos(AdmissionCallback<List<String>> callback) {
        ApiCallHelper.enqueueSimple(
                api.getSubjectCombos(),
                false,
                "Không tải được danh sách tổ hợp môn",
                "Lỗi kết nối",
                list -> callback.onSuccess(list != null ? list : Collections.emptyList()),
                callback::onError
        );
    }

    public void getUniversities(AdmissionCallback<List<UniversityResponse>> callback) {
        ApiCallHelper.enqueueSimple(
                api.getUniversities(),
                false,
                "Không tải được danh sách trường đại học",
                "Lỗi kết nối",
                list -> callback.onSuccess(list != null ? list : Collections.emptyList()),
                callback::onError
        );
    }

    public void predict(
            Map<String, Object> body,
            AdmissionCallback<AdmissionPredictionResponse> callback
    ) {
        ApiCallHelper.enqueueSimple(
                api.predict(body),
                true,
                "Không dự đoán được khả năng trúng tuyển",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }
}
