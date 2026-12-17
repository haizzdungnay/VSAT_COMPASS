package com.example.v_sat_compass.data.api;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import com.example.v_sat_compass.BuildConfig;
import com.example.v_sat_compass.VsatApp;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.AuthResponse;
import com.example.v_sat_compass.ui.auth.LoginActivity;
import com.example.v_sat_compass.util.SecurePreferencesHelper;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Authenticator;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiClient {
    private static final String TAG = "ApiClient";
    private static final String EMULATOR_LOCAL_HOST = "10.0.2.2";
    private static final boolean CLIENT_SIDE_EXAM_PROCESSING = true;

    public static final boolean USE_BACKEND_EXAM_CONTENT = true;

    public interface SessionExpiredListener {
        void onSessionExpired();
    }

    private static final Object REFRESH_LOCK = new Object();
    private static final AtomicBoolean SESSION_EXPIRED_DISPATCHED = new AtomicBoolean(false);
    private static Retrofit retrofit;
    private static AuthApi refreshAuthApi;
    private static String baseUrlOverrideForTest;
    private static volatile SessionExpiredListener sessionExpiredListener;

    public static void setSessionExpiredListener(SessionExpiredListener listener) {
        sessionExpiredListener = listener;
    }

    public static void setBaseUrlOverrideForTest(String baseUrl) {
        baseUrlOverrideForTest = baseUrl;
        retrofit = null;
        refreshAuthApi = null;
        SESSION_EXPIRED_DISPATCHED.set(false);
    }

    public static Retrofit getClient() {
        if (retrofit == null) {
            String baseUrl = resolveBaseUrl();
            Log.i(TAG, "Using backend URL: " + baseUrl);

            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.setLevel(BuildConfig.DEBUG
                    ? HttpLoggingInterceptor.Level.BASIC
                    : HttpLoggingInterceptor.Level.NONE);
            logging.redactHeader("Authorization");
            logging.redactHeader("Cookie");

            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(logging)
                    .addInterceptor(chain -> {
                        Request original = chain.request();
                        String token = getAccessToken();
                        if (token != null && original.header("Authorization") == null) {
                            Request.Builder builder = original.newBuilder()
                                    .header("Authorization", "Bearer " + token);
                            return chain.proceed(builder.build());
                        }
                        return chain.proceed(original);
                    })
                    .authenticator(new TokenAuthenticator())
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .build();

            retrofit = new Retrofit.Builder()
                    .baseUrl(baseUrl)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return retrofit;
    }

    private static AuthApi getRefreshAuthApi() {
        if (refreshAuthApi == null) {
            OkHttpClient plainClient = new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .build();
            refreshAuthApi = new Retrofit.Builder()
                    .baseUrl(resolveBaseUrl())
                    .client(plainClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(AuthApi.class);
        }
        return refreshAuthApi;
    }

    private static final class TokenAuthenticator implements Authenticator {
        @Override
        public Request authenticate(Route route, Response response) throws IOException {
            String path = response.request().url().encodedPath();
            if (path.endsWith("/auth/login")
                    || path.endsWith("/auth/register")
                    || path.endsWith("/auth/refresh")
                    || path.endsWith("/auth/logout")
                    || path.endsWith("/auth/forgot-password")
                    || path.endsWith("/auth/reset-password")
                    || path.endsWith("/auth/google")) {
                return null;
            }
            if (responseCount(response) >= 2) {
                return null;
            }

            synchronized (REFRESH_LOCK) {
                String currentAccess = getAccessToken();
                String reqAuth = response.request().header("Authorization");
                String reqToken = (reqAuth != null && reqAuth.startsWith("Bearer "))
                        ? reqAuth.substring(7) : null;

                if (currentAccess != null && !currentAccess.equals(reqToken)) {
                    return response.request().newBuilder()
                            .header("Authorization", "Bearer " + currentAccess)
                            .build();
                }

                String refreshToken = getRefreshToken();
                if (refreshToken == null || refreshToken.trim().isEmpty()) {
                    handleSessionExpired();
                    return null;
                }

                try {
                    retrofit2.Response<ApiResponse<AuthResponse>> refreshResp = getRefreshAuthApi()
                            .refreshToken(Collections.singletonMap("refreshToken", refreshToken))
                            .execute();
                    if (refreshResp.isSuccessful()
                            && refreshResp.body() != null
                            && refreshResp.body().isSuccess()
                            && refreshResp.body().getData() != null) {
                        AuthResponse data = refreshResp.body().getData();
                        if (data.getAccessToken() != null && !data.getAccessToken().isEmpty()) {
                            saveTokens(data.getAccessToken(), data.getRefreshToken());
                            return response.request().newBuilder()
                                    .header("Authorization", "Bearer " + data.getAccessToken())
                                    .build();
                        }
                    }
                    int code = refreshResp.code();
                    if (code == 401 || code == 403 || !refreshResp.isSuccessful()) {
                        handleSessionExpired();
                        return null;
                    }
                } catch (IOException e) {
                    Log.w(TAG, "Token refresh network failure (keeping local session): " + e.getMessage());
                    return null;
                } catch (Exception e) {
                    Log.w(TAG, "Token refresh failed: " + e.getMessage());
                }

                handleSessionExpired();
                return null;
            }
        }

        private void handleSessionExpired() {
            boolean hadToken = getAccessToken() != null || getRefreshToken() != null;
            clearTokens();
            if (!hadToken || !SESSION_EXPIRED_DISPATCHED.compareAndSet(false, true)) {
                return;
            }
            SessionExpiredListener listener = sessionExpiredListener;
            if (listener != null) {
                listener.onSessionExpired();
                return;
            }
            VsatApp app = VsatApp.getInstance();
            if (app != null) {
                Intent intent = new Intent(app, LoginActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                app.startActivity(intent);
            }
        }

        private int responseCount(Response response) {
            int result = 1;
            Response prior = response.priorResponse();
            while (prior != null) {
                result++;
                prior = prior.priorResponse();
            }
            return result;
        }
    }

    public static String getCurrentBaseUrl() {
        return resolveBaseUrl();
    }

    private static String resolveBaseUrl() {
        if (baseUrlOverrideForTest != null) {
            return baseUrlOverrideForTest;
        }
        if (!BuildConfig.USE_LOCAL_BACKEND) {
            return BuildConfig.BASE_URL_CLOUD;
        }

        String host = isProbablyRunningOnEmulator() ? EMULATOR_LOCAL_HOST : BuildConfig.LOCAL_LAN_HOST;
        return "http://" + host + ":" + BuildConfig.LOCAL_BACKEND_PORT + "/api/v1/";
    }

    private static boolean isProbablyRunningOnEmulator() {
        return Build.FINGERPRINT.startsWith("generic")
                || Build.FINGERPRINT.startsWith("unknown")
                || Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.MODEL.contains("Android SDK built for x86")
                || Build.MANUFACTURER.contains("Genymotion")
                || Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu")
                || Build.PRODUCT.contains("sdk")
                || Build.PRODUCT.contains("emulator")
                || Build.PRODUCT.contains("emu64")
                || Build.BRAND.startsWith("generic")
                || Build.DEVICE.startsWith("generic")
                || Build.DEVICE.contains("emulator")
                || Build.DEVICE.contains("emu64")
                || "google_sdk".equals(Build.PRODUCT);
    }

    private static SharedPreferences prefs() {
        return SecurePreferencesHelper.getPrefs(VsatApp.getInstance());
    }

    private static String getAccessToken() {
        return prefs().getString("access_token", null);
    }

    public static String getRefreshToken() {
        return prefs().getString("refresh_token", null);
    }

    public static void saveTokens(String accessToken, String refreshToken) {
        SESSION_EXPIRED_DISPATCHED.set(false);
        prefs().edit()
                .putString("access_token", accessToken)
                .putString("refresh_token", refreshToken)
                .apply();
    }

    public static void clearTokens() {
        prefs().edit()
                .remove("access_token")
                .remove("refresh_token")
                .remove("user_role")
                .remove("user_name")
                .remove("user_email")
                .remove("user_id")
                .apply();
        retrofit = null;
        refreshAuthApi = null;
    }

    public static boolean isLoggedIn() {
        return getAccessToken() != null;
    }

    public static boolean isClientSideExamProcessingEnabled() {
        return CLIENT_SIDE_EXAM_PROCESSING;
    }
}
