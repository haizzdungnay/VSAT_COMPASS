package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.AdminApi;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.AdminStats;

/**
 * Repository wrapping {@link AdminApi#getDashboardStats()} for the admin dashboard.
 */
public class AdminDashboardRepository {

    private final AdminApi api;

    public AdminDashboardRepository() {
        this(ApiClient.getClient().create(AdminApi.class));
    }

    public AdminDashboardRepository(AdminApi api) {
        this.api = api;
    }

    public interface StatsCallback {
        void onSuccess(AdminStats stats);
        void onError(String message);
    }

    public void loadDashboardStats(StatsCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.getDashboardStats(),
                true,
                "Không tải được thống kê tổng quan",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }
}
