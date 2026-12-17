package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.LeaderboardApi;
import com.example.v_sat_compass.data.model.LeaderboardEntry;
import com.example.v_sat_compass.data.model.LeaderboardMe;
import com.example.v_sat_compass.data.model.LeaderboardOptInRequest;

import java.util.ArrayList;
import java.util.List;

public class LeaderboardRepository {

    private final LeaderboardApi api;

    public LeaderboardRepository() {
        this(ApiClient.getClient().create(LeaderboardApi.class));
    }

    public LeaderboardRepository(LeaderboardApi api) {
        this.api = api;
    }

    public interface EntriesCallback {
        void onSuccess(List<LeaderboardEntry> entries);
        void onError(String message);
    }

    public interface MeCallback {
        void onSuccess(LeaderboardMe me);
        void onError(String message);
    }

    public void getTop(int limit, EntriesCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.getTop(limit),
                false,
                "Không tải được bảng xếp hạng",
                "Lỗi kết nối",
                list -> callback.onSuccess(list != null ? list : new ArrayList<>()),
                callback::onError
        );
    }

    public void getMe(MeCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.getMe(),
                true,
                "Không tải được trạng thái bảng xếp hạng",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }

    public void setOptIn(boolean optIn, MeCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.setOptIn(new LeaderboardOptInRequest(optIn)),
                true,
                "Không cập nhật được trạng thái",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }
}
