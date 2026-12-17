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

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthRepository {

    private static final String NETWORK_ERROR_PREFIX = "Không thể kết nối máy chủ: ";
    private static final String DEFAULT_NETWORK_ERROR = "Lỗi mạng";

    private final AuthApi authApi;

    public interface AuthCallback<T> {
        void onSuccess(T data);
        void onError(String message);
    }

    public AuthRepository() {
        this(ApiClient.getClient().create(AuthApi.class));
    }

    AuthRepository(AuthApi authApi) {
        this.authApi = authApi;
    }

    public LiveData<Resource<AuthResponse>> login(String email, String password) {
        return enqueueAuthCall(
                authApi.login(new LoginRequest(email, password)),
                "Email hoặc mật khẩu không đúng"
        );
    }

    public LiveData<Resource<AuthResponse>> register(String email, String password, String fullName) {
        return enqueueAuthCall(
                authApi.register(new RegisterRequest(email, password, fullName)),
                "Đăng ký thất bại. Vui lòng kiểm tra lại thông tin."
        );
    }

    public LiveData<Resource<AuthResponse>> loginWithGoogle(String idToken, String deviceInfo) {
        Map<String, String> body = new HashMap<>();
        body.put("idToken", idToken);
        if (deviceInfo != null && !deviceInfo.trim().isEmpty()) {
            body.put("deviceInfo", deviceInfo.trim());
        }
        return enqueueAuthCall(
                authApi.loginWithGoogle(body),
                "Đăng nhập bằng Google thất bại"
        );
    }

    public LiveData<Resource<String>> forgotPassword(String email) {
        return enqueueVoidMessageCall(
                authApi.forgotPassword(Collections.singletonMap("email", email)),
                "Nếu email tồn tại trong hệ thống, mã đặt lại mật khẩu đã được gửi.",
                "Không gửi được yêu cầu đặt lại mật khẩu",
                null
        );
    }

    public LiveData<Resource<String>> resetPassword(String token, String newPassword) {
        Map<String, String> body = new HashMap<>();
        body.put("token", token);
        body.put("newPassword", newPassword);
        return enqueueVoidMessageCall(
                authApi.resetPassword(body),
                "Đặt lại mật khẩu thành công",
                "Mã đặt lại không hợp lệ hoặc đã hết hạn",
                null
        );
    }

    public LiveData<Resource<String>> sendVerifyEmail() {
        return enqueueVoidMessageCall(
                authApi.sendVerifyEmail(),
                "Đã gửi mã OTP xác thực tới email của bạn",
                "Không gửi được mã OTP xác thực",
                null
        );
    }

    public LiveData<Resource<UserProfile>> confirmVerifyEmail(String otp) {
        return enqueueLiveData(
                authApi.confirmVerifyEmail(Collections.singletonMap("otp", otp)),
                false,
                "Mã OTP không đúng hoặc đã hết hạn",
                NETWORK_ERROR_PREFIX,
                ApiResponse::getData
        );
    }

    public LiveData<Resource<UserProfile>> updateProfile(UpdateProfileRequest request) {
        return enqueueLiveData(
                authApi.updateProfile(request),
                true,
                "Không cập nhật được hồ sơ",
                "Lỗi kết nối khi cập nhật hồ sơ: ",
                body -> {
                    UserProfile user = body.getData();
                    UserRoleHelper.saveUserInfo(
                            user.getId(), user.getFullName(), user.getEmail(), user.getRole());
                    return user;
                }
        );
    }

    public LiveData<Resource<String>> deleteMyAccount(String password) {
        return deleteMyAccount(password, null);
    }

    public LiveData<Resource<String>> deleteMyAccount(String password, String googleIdToken) {
        Map<String, String> body = new HashMap<>();
        if (password != null && !password.isEmpty()) {
            body.put("password", password);
        }
        if (googleIdToken != null && !googleIdToken.trim().isEmpty()) {
            body.put("googleIdToken", googleIdToken.trim());
        }
        return enqueueVoidMessageCall(
                authApi.deleteMyAccount(body),
                "Tài khoản đã được xóa",
                "Không thể xóa tài khoản. Vui lòng kiểm tra thông tin xác nhận.",
                ApiClient::clearTokens
        );
    }

    public LiveData<Resource<UserProfile>> getMe() {
        MutableLiveData<Resource<UserProfile>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());
        getMe(new AuthCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile data) {
                result.setValue(Resource.success(data));
            }

            @Override
            public void onError(String message) {
                result.setValue(Resource.error(message));
            }
        });
        return result;
    }

    public void getMe(AuthCallback<UserProfile> callback) {
        ApiCallHelper.enqueueSimple(
                authApi.getMe(),
                true,
                "Không lấy được thông tin tài khoản",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }

    public void changePassword(
            String currentPassword,
            String newPassword,
            AuthCallback<Void> callback
    ) {
        Map<String, String> body = new HashMap<>();
        body.put("oldPassword", currentPassword);
        body.put("newPassword", newPassword);
        ApiCallHelper.enqueueSimple(
                authApi.changePassword(body),
                false,
                "Không đổi được mật khẩu. Kiểm tra lại mật khẩu cũ.",
                "Lỗi kết nối khi đổi mật khẩu",
                callback::onSuccess,
                callback::onError
        );
    }

    public void logout() {
        String refreshToken = ApiClient.getRefreshToken();
        if (refreshToken != null && !refreshToken.isEmpty()) {
            Map<String, String> body = new HashMap<>();
            body.put("refreshToken", refreshToken);
            authApi.logout(body).enqueue(new Callback<ApiResponse<Void>>() {
                @Override
                public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                    // Best-effort remote token revocation; local tokens are cleared immediately.
                }

                @Override
                public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                    // Local session already cleared; ignore transient network error on logout.
                }
            });
        }
        ApiClient.clearTokens();
    }

    private LiveData<Resource<AuthResponse>> enqueueAuthCall(
            Call<ApiResponse<AuthResponse>> call,
            String fallbackError
    ) {
        return enqueueLiveData(
                call,
                true,
                fallbackError,
                NETWORK_ERROR_PREFIX,
                body -> {
                    AuthResponse auth = body.getData();
                    ApiClient.saveTokens(auth.getAccessToken(), auth.getRefreshToken());
                    if (auth.getUser() != null) {
                        UserRoleHelper.saveUserInfo(
                                auth.getUser().getId(),
                                auth.getUser().getFullName(),
                                auth.getUser().getEmail(),
                                auth.getUser().getRole()
                        );
                    }
                    return auth;
                }
        );
    }

    private LiveData<Resource<String>> enqueueVoidMessageCall(
            Call<ApiResponse<Void>> call,
            String defaultSuccessMessage,
            String fallbackError,
            Runnable onBeforeSuccess
    ) {
        return enqueueLiveData(
                call,
                false,
                fallbackError,
                NETWORK_ERROR_PREFIX,
                body -> {
                    if (onBeforeSuccess != null) {
                        onBeforeSuccess.run();
                    }
                    String msg = body.getMessage();
                    return msg != null && !msg.isEmpty() ? msg : defaultSuccessMessage;
                }
        );
    }

    private <T, R> LiveData<Resource<R>> enqueueLiveData(
            Call<ApiResponse<T>> call,
            boolean requireNonNullData,
            String fallbackError,
            String networkErrorPrefix,
            Function<ApiResponse<T>, R> onSuccess
    ) {
        MutableLiveData<Resource<R>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());
        call.enqueue(new Callback<ApiResponse<T>>() {
            @Override
            public void onResponse(
                    Call<ApiResponse<T>> call,
                    Response<ApiResponse<T>> response
            ) {
                ApiResponse<T> body = response.body();
                if (response.isSuccessful() && body != null && body.isSuccess()
                        && (!requireNonNullData || body.getData() != null)) {
                    result.setValue(Resource.success(onSuccess.apply(body)));
                } else {
                    result.setValue(Resource.error(
                            ApiErrorParser.extractMessageWithStatus(response, fallbackError)));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<T>> call, Throwable t) {
                result.setValue(Resource.error(
                        networkErrorPrefix + ApiErrorParser.safeNetworkMessage(t, DEFAULT_NETWORK_ERROR)));
            }
        });
        return result;
    }
}
