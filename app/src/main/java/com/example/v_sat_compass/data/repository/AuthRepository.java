package com.example.v_sat_compass.data.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.AuthApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.AuthResponse;
import com.example.v_sat_compass.data.model.LoginRequest;
import com.example.v_sat_compass.data.model.RegisterRequest;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.util.UserRoleHelper;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthRepository {

    private final AuthApi authApi;

    public AuthRepository() {
        this(ApiClient.getClient().create(AuthApi.class));
    }

    AuthRepository(AuthApi authApi) {
        this.authApi = authApi;
    }

    public LiveData<Resource<AuthResponse>> login(String email, String password) {
        MutableLiveData<Resource<AuthResponse>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        authApi.login(new LoginRequest(email, password)).enqueue(new Callback<ApiResponse<AuthResponse>>() {
            @Override
            public void onResponse(Call<ApiResponse<AuthResponse>> call, Response<ApiResponse<AuthResponse>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    AuthResponse auth = response.body().getData();
                    ApiClient.saveTokens(auth.getAccessToken(), auth.getRefreshToken());
                    if (auth.getUser() != null) {
                        UserRoleHelper.saveUserInfo(
                                auth.getUser().getId(),
                                auth.getUser().getFullName(),
                                auth.getUser().getEmail(),
                                auth.getUser().getRole()
                        );
                    }
                    result.setValue(Resource.success(auth));
                } else {
                    result.setValue(Resource.error(extractErrorMessage(response, "Email hoặc mật khẩu không đúng")));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<AuthResponse>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + (t.getMessage() != null ? t.getMessage() : "Lỗi mạng")));
            }
        });
        return result;
    }

    public LiveData<Resource<AuthResponse>> register(String email, String password, String fullName) {
        MutableLiveData<Resource<AuthResponse>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        authApi.register(new RegisterRequest(email, password, fullName)).enqueue(new Callback<ApiResponse<AuthResponse>>() {
            @Override
            public void onResponse(Call<ApiResponse<AuthResponse>> call, Response<ApiResponse<AuthResponse>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    AuthResponse auth = response.body().getData();
                    ApiClient.saveTokens(auth.getAccessToken(), auth.getRefreshToken());
                    if (auth.getUser() != null) {
                        UserRoleHelper.saveUserInfo(
                                auth.getUser().getId(),
                                auth.getUser().getFullName(),
                                auth.getUser().getEmail(),
                                auth.getUser().getRole()
                        );
                    }
                    result.setValue(Resource.success(auth));
                } else {
                    result.setValue(Resource.error(extractErrorMessage(response, "Đăng ký thất bại. Vui lòng kiểm tra lại thông tin.")));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<AuthResponse>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + (t.getMessage() != null ? t.getMessage() : "Lỗi mạng")));
            }
        });
        return result;
    }

    public LiveData<Resource<UserProfile>> getMe() {
        MutableLiveData<Resource<UserProfile>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        authApi.getMe().enqueue(new Callback<ApiResponse<UserProfile>>() {
            @Override
            public void onResponse(Call<ApiResponse<UserProfile>> call, Response<ApiResponse<UserProfile>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    result.setValue(Resource.success(response.body().getData()));
                } else {
                    result.setValue(Resource.error("Không lấy được thông tin tài khoản"));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<UserProfile>> call, Throwable t) {
                result.setValue(Resource.error("Lỗi kết nối: " + t.getMessage()));
            }
        });
        return result;
    }

    public void logout() {
        String refreshToken = ApiClient.getRefreshToken();
        if (refreshToken != null && !refreshToken.isEmpty()) {
            Map<String, String> body = new HashMap<>();
            body.put("refreshToken", refreshToken);
            authApi.logout(body).enqueue(new Callback<ApiResponse<Void>>() {
                @Override public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {}
                @Override public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {}
            });
        }
        ApiClient.clearTokens();
    }

    private String extractErrorMessage(Response<?> response, String fallback) {
        try {
            ResponseBody errorBody = response.errorBody();
            if (errorBody != null) {
                String raw = errorBody.string();
                JSONObject json = new JSONObject(raw);
                if (json.has("error") && !json.isNull("error")) {
                    JSONObject errObj = json.optJSONObject("error");
                    if (errObj != null && errObj.has("message")) {
                        String msg = errObj.optString("message");
                        if (!msg.isEmpty()) return msg;
                    }
                }
                if (json.has("message") && !json.isNull("message")) {
                    String msg = json.optString("message");
                    if (!msg.isEmpty()) return msg;
                }
            }
        } catch (Exception ignored) {
        }
        return fallback + " (HTTP " + response.code() + ")";
    }
}
