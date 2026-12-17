package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.AdminApi;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.UserItem;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;

public class AdminUserRepository {

    private final AdminApi adminApi;

    public AdminUserRepository() {
        this(ApiClient.getClient().create(AdminApi.class));
    }

    public AdminUserRepository(AdminApi adminApi) {
        this.adminApi = adminApi;
    }

    public interface UsersCallback {
        void onSuccess(List<UserItem> users);
        void onError(String message);
    }

    public interface VoidCallback {
        void onSuccess();
        void onError(String message);
    }

    public void loadUsers(String roleFilter, UsersCallback callback) {
        ApiCallHelper.enqueueSimple(
                adminApi.getUsers(roleFilter, null, null, 0, 50),
                false,
                "Không tải được danh sách người dùng",
                "Lỗi mạng",
                page -> callback.onSuccess(
                        page != null && page.getContent() != null
                                ? page.getContent()
                                : Collections.emptyList()
                ),
                callback::onError
        );
    }

    public void updateRole(Long userId, String role, VoidCallback callback) {
        Map<String, String> body = new HashMap<>();
        body.put("role", role);
        enqueueVoid(adminApi.updateUserRole(userId, body), "Không cập nhật được vai trò người dùng", callback);
    }

    public void lockUser(Long userId, VoidCallback callback) {
        enqueueVoid(adminApi.lockUser(userId), "Không khóa được tài khoản", callback);
    }

    public void unlockUser(Long userId, VoidCallback callback) {
        enqueueVoid(adminApi.unlockUser(userId), "Không mở khóa được tài khoản", callback);
    }

    private void enqueueVoid(Call<ApiResponse<Void>> call, String fallbackError, VoidCallback callback) {
        ApiCallHelper.enqueueSimple(
                call,
                false,
                fallbackError,
                "Lỗi mạng",
                ignored -> callback.onSuccess(),
                callback::onError
        );
    }
}
