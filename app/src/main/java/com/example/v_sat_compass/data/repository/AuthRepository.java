package com.example.v_sat_compass.data.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.AuthApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.AuthResponse;
import com.example.v_sat_compass.data.model.LoginRequest;
import com.example.v_sat_compass.data.model.RegisterRequest;
import com.example.v_sat_compass.data.model.UpdateProfileRequest;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.util.UserRoleHelper;

import org.json.JSONObject;

import java.util.Collections;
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
                handleAuthSuccessOrError(response, result, "Email hoặc mật khẩu không đúng");
            }

            @Override
            public void onFailure(Call<ApiResponse<AuthResponse>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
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
                handleAuthSuccessOrError(response, result, "Đăng ký thất bại. Vui lòng kiểm tra lại thông tin.");
            }

            @Override
            public void onFailure(Call<ApiResponse<AuthResponse>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
            }
        });
        return result;
    }

    public LiveData<Resource<AuthResponse>> loginWithGoogle(String idToken, String deviceInfo) {
        MutableLiveData<Resource<AuthResponse>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        Map<String, String> body = new HashMap<>();
        body.put("idToken", idToken);
        if (deviceInfo != null && !deviceInfo.trim().isEmpty()) {
            body.put("deviceInfo", deviceInfo.trim());
        }
        authApi.loginWithGoogle(body).enqueue(new Callback<ApiResponse<AuthResponse>>() {
            @Override
            public void onResponse(Call<ApiResponse<AuthResponse>> call, Response<ApiResponse<AuthResponse>> response) {
                handleAuthSuccessOrError(response, result, "Đăng nhập bằng Google thất bại");
            }

            @Override
            public void onFailure(Call<ApiResponse<AuthResponse>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
            }
        });
        return result;
    }

    public LiveData<Resource<String>> forgotPassword(String email) {
        MutableLiveData<Resource<String>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        authApi.forgotPassword(Collections.singletonMap("email", email))
                .enqueue(new Callback<ApiResponse<Void>>() {
                    @Override
                    public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                        if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                            String msg = response.body().getMessage();
                            result.setValue(Resource.success(msg != null && !msg.isEmpty()
                                    ? msg
                                    : "Nếu email tồn tại trong hệ thống, mã đặt lại mật khẩu đã được gửi."));
                        } else {
                            result.setValue(Resource.error(extractErrorMessage(response, "Không gửi được yêu cầu đặt lại mật khẩu")));
                        }
                    }

                    @Override
                    public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                        result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
                    }
                });
        return result;
    }

    public LiveData<Resource<String>> resetPassword(String token, String newPassword) {
        MutableLiveData<Resource<String>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        Map<String, String> body = new HashMap<>();
        body.put("token", token);
        body.put("newPassword", newPassword);
        authApi.resetPassword(body).enqueue(new Callback<ApiResponse<Void>>() {
            @Override
            public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    String msg = response.body().getMessage();
                    result.setValue(Resource.success(msg != null && !msg.isEmpty()
                            ? msg : "Đặt lại mật khẩu thành công"));
                } else {
                    result.setValue(Resource.error(extractErrorMessage(response, "Mã đặt lại không hợp lệ hoặc đã hết hạn")));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
            }
        });
        return result;
    }

    public LiveData<Resource<String>> sendVerifyEmail() {
        MutableLiveData<Resource<String>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        authApi.sendVerifyEmail().enqueue(new Callback<ApiResponse<Void>>() {
            @Override
            public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    String msg = response.body().getMessage();
                    result.setValue(Resource.success(msg != null && !msg.isEmpty()
                            ? msg : "Đã gửi mã OTP xác thực tới email của bạn"));
                } else {
                    result.setValue(Resource.error(extractErrorMessage(response, "Không gửi được mã OTP xác thực")));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
            }
        });
        return result;
    }

    public LiveData<Resource<UserProfile>> confirmVerifyEmail(String otp) {
        MutableLiveData<Resource<UserProfile>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        authApi.confirmVerifyEmail(Collections.singletonMap("otp", otp))
                .enqueue(new Callback<ApiResponse<UserProfile>>() {
                    @Override
                    public void onResponse(Call<ApiResponse<UserProfile>> call, Response<ApiResponse<UserProfile>> response) {
                        if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                            result.setValue(Resource.success(response.body().getData()));
                        } else {
                            result.setValue(Resource.error(extractErrorMessage(response, "Mã OTP không đúng hoặc đã hết hạn")));
                        }
                    }

                    @Override
                    public void onFailure(Call<ApiResponse<UserProfile>> call, Throwable t) {
                        result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
                    }
                });
        return result;
    }

    public LiveData<Resource<UserProfile>> updateProfile(UpdateProfileRequest request) {
        MutableLiveData<Resource<UserProfile>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        authApi.updateProfile(request).enqueue(new Callback<ApiResponse<UserProfile>>() {
            @Override
            public void onResponse(Call<ApiResponse<UserProfile>> call, Response<ApiResponse<UserProfile>> response) {
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    UserProfile user = response.body().getData();
                    UserRoleHelper.saveUserInfo(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
                    result.setValue(Resource.success(user));
                } else {
                    result.setValue(Resource.error(extractErrorMessage(response, "Không cập nhật được hồ sơ")));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<UserProfile>> call, Throwable t) {
                result.setValue(Resource.error("Lỗi kết nối khi cập nhật hồ sơ: " + safeMsg(t)));
            }
        });
        return result;
    }

    public LiveData<Resource<String>> deleteMyAccount(String password) {
        return deleteMyAccount(password, null);
    }

    public LiveData<Resource<String>> deleteMyAccount(String password, String googleIdToken) {
        MutableLiveData<Resource<String>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        Map<String, String> body = new HashMap<>();
        if (password != null && !password.isEmpty()) {
            body.put("password", password);
        }
        if (googleIdToken != null && !googleIdToken.trim().isEmpty()) {
            body.put("googleIdToken", googleIdToken.trim());
        }
        authApi.deleteMyAccount(body).enqueue(new Callback<ApiResponse<Void>>() {
            @Override
            public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    ApiClient.clearTokens();
                    String msg = response.body().getMessage();
                    result.setValue(Resource.success(msg != null && !msg.isEmpty()
                            ? msg : "Tài khoản đã được xóa"));
                } else {
                    result.setValue(Resource.error(extractErrorMessage(response, "Không thể xóa tài khoản. Vui lòng kiểm tra thông tin xác nhận.")));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                result.setValue(Resource.error("Không thể kết nối máy chủ: " + safeMsg(t)));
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
                result.setValue(Resource.error("Lỗi kết nối: " + safeMsg(t)));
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

    private void handleAuthSuccessOrError(
            Response<ApiResponse<AuthResponse>> response,
            MutableLiveData<Resource<AuthResponse>> result,
            String fallbackError
    ) {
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
            result.setValue(Resource.error(extractErrorMessage(response, fallbackError)));
        }
    }

    private String safeMsg(Throwable t) {
        return t != null && t.getMessage() != null ? t.getMessage() : "Lỗi mạng";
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
