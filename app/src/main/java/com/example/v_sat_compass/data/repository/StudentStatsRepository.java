package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.StudentStatsApi;
import com.example.v_sat_compass.data.model.TopicStatsResponse;

import java.util.Collections;
import java.util.List;

public class StudentStatsRepository {

    private final StudentStatsApi api;

    public StudentStatsRepository() {
        this(ApiClient.getClient().create(StudentStatsApi.class));
    }

    public StudentStatsRepository(StudentStatsApi api) {
        this.api = api;
    }

    public interface TopicStatsCallback {
        void onSuccess(List<TopicStatsResponse> topics);
        void onError(String message);
    }

    public void loadTopicStats(TopicStatsCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.getTopicStats(),
                false,
                "Không tải được thống kê chủ đề",
                "Lỗi mạng",
                data -> callback.onSuccess(data != null ? data : Collections.emptyList()),
                callback::onError
        );
    }

    public void loadWeakTopicStats(TopicStatsCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.getWeakTopicStats(),
                false,
                "Không tải được chủ đề yếu",
                "Lỗi mạng",
                data -> callback.onSuccess(data != null ? data : Collections.emptyList()),
                callback::onError
        );
    }
}
