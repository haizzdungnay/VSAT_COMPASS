package com.example.v_sat_compass.data.repository;

import android.content.SharedPreferences;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.LiveData;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.AuthApi;
import com.example.v_sat_compass.data.model.AuthResponse;
import com.example.v_sat_compass.data.model.UpdateProfileRequest;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.util.SecurePreferencesHelper;

import okhttp3.mockwebserver.RecordedRequest;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.*;

public class AuthRepositoryTest {

    @Rule
    public InstantTaskExecutorRule instantExecutorRule = new InstantTaskExecutorRule();

    private MockWebServer server;
    private InMemorySharedPreferences prefs;
    private AuthRepository repo;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        prefs = new InMemorySharedPreferences();
        SecurePreferencesHelper.setOverrideForTest(prefs);
        ApiClient.setBaseUrlOverrideForTest(server.url("/api/v1/").toString());

        AuthApi directAuthApi = new Retrofit.Builder()
                .baseUrl(server.url("/api/v1/"))
                .client(new OkHttpClient.Builder().build())
                .callbackExecutor(Runnable::run)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(AuthApi.class);
        repo = new AuthRepository(directAuthApi);
    }

    @After
    public void tearDown() throws Exception {
        ApiClient.setBaseUrlOverrideForTest(null);
        SecurePreferencesHelper.setOverrideForTest(null);
        server.shutdown();
    }

    @Test
    public void login_http401_emitsErrorAndDoesNotStoreOfflineToken() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .setBody("{\"success\":false,\"error\":{\"code\":\"AUTH_INVALID_CREDENTIALS\",\"message\":\"Sai mật khẩu\"}}"));

        Resource<AuthResponse> result = awaitTerminal(repo.login("user@vsat.com", "wrong"));

        assertNotNull(result);
        assertEquals(Resource.Status.ERROR, result.getStatus());
        assertFalse(ApiClient.isLoggedIn());
        assertNull(prefs.getString("access_token", null));
    }

    @Test
    public void login_networkError_emitsErrorAndDoesNotBypass() throws Exception {
        server.shutdown();

        Resource<AuthResponse> result = awaitTerminal(repo.login("user@vsat.com", "pass"));

        assertNotNull(result);
        assertEquals(Resource.Status.ERROR, result.getStatus());
        assertFalse(ApiClient.isLoggedIn());
    }

    @Test
    public void clearTokens_removesAuthKeysButPreservesOfflineAesKey() {
        prefs.edit()
                .putString("access_token", "acc")
                .putString("refresh_token", "ref")
                .putString("user_role", "STUDENT")
                .putString("user_name", "Student")
                .putString("user_email", "s@vsat.com")
                .putLong("user_id", 42L)
                .putString("offline_bundle_aes_key_v2", "BASE64_KEY_KEEP")
                .apply();

        ApiClient.clearTokens();

        assertNull(prefs.getString("access_token", null));
        assertNull(prefs.getString("refresh_token", null));
        assertNull(prefs.getString("user_role", null));
        assertNull(prefs.getString("user_name", null));
        assertNull(prefs.getString("user_email", null));
        assertEquals(0L, prefs.getLong("user_id", 0L));
        assertEquals("BASE64_KEY_KEEP", prefs.getString("offline_bundle_aes_key_v2", null));
    }

    @Test
    public void forgotPassword_postsEmailAndEmitsSuccess() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"message\":\"Đã gửi hướng dẫn đặt lại mật khẩu\"}"));

        Resource<String> result = awaitTerminal(repo.forgotPassword("student@vsat.vn"));
        RecordedRequest req = server.takeRequest();

        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/auth/forgot-password", req.getPath());
        assertTrue(req.getBody().readUtf8().contains("student@vsat.vn"));
        assertEquals(Resource.Status.SUCCESS, result.getStatus());
        assertEquals("Đã gửi hướng dẫn đặt lại mật khẩu", result.getData());
    }

    @Test
    public void resetPassword_postsTokenAndNewPassword() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"message\":\"Đặt lại mật khẩu thành công\"}"));

        Resource<String> result = awaitTerminal(repo.resetPassword("tok-123", "NewPass123"));
        RecordedRequest req = server.takeRequest();

        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/auth/reset-password", req.getPath());
        String body = req.getBody().readUtf8();
        assertTrue(body.contains("\"token\":\"tok-123\""));
        assertTrue(body.contains("\"newPassword\":\"NewPass123\""));
        assertEquals(Resource.Status.SUCCESS, result.getStatus());
    }

    @Test
    public void verifyEmail_sendAndConfirm_workEndToEnd() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"message\":\"Đã gửi OTP\"}"));
        Resource<String> sendRes = awaitTerminal(repo.sendVerifyEmail());
        RecordedRequest sendReq = server.takeRequest();
        assertEquals("POST", sendReq.getMethod());
        assertEquals("/api/v1/auth/verify-email/send", sendReq.getPath());
        assertEquals(Resource.Status.SUCCESS, sendRes.getStatus());

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":{\"id\":1,\"email\":\"a@b.vn\",\"emailVerified\":true}}"));
        Resource<UserProfile> confirmRes = awaitTerminal(repo.confirmVerifyEmail("123456"));
        RecordedRequest confirmReq = server.takeRequest();
        assertEquals("POST", confirmReq.getMethod());
        assertEquals("/api/v1/auth/verify-email/confirm", confirmReq.getPath());
        assertTrue(confirmReq.getBody().readUtf8().contains("\"otp\":\"123456\""));
        assertEquals(Resource.Status.SUCCESS, confirmRes.getStatus());
        assertNotNull(confirmRes.getData());
        assertTrue(confirmRes.getData().isEmailVerified());
    }

    @Test
    public void loginWithGoogle_storesTokensAndUserInfo() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":{\"accessToken\":\"g-acc\",\"refreshToken\":\"g-ref\","
                        + "\"user\":{\"id\":9,\"email\":\"g@vsat.vn\",\"fullName\":\"Google User\",\"role\":\"STUDENT\"}}}"));

        Resource<AuthResponse> res = awaitTerminal(repo.loginWithGoogle("id-tok-xyz", "Pixel"));
        RecordedRequest req = server.takeRequest();

        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/auth/google", req.getPath());
        assertTrue(req.getBody().readUtf8().contains("\"idToken\":\"id-tok-xyz\""));
        assertEquals(Resource.Status.SUCCESS, res.getStatus());
        assertEquals("g-acc", prefs.getString("access_token", null));
        assertEquals("g-ref", prefs.getString("refresh_token", null));
    }

    @Test
    public void deleteMyAccount_sendsDeleteWithPasswordAndClearsTokens() throws Exception {
        ApiClient.saveTokens("acc-to-clear", "ref-to-clear");
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"message\":\"Tài khoản đã được xóa\"}"));

        Resource<String> res = awaitTerminal(repo.deleteMyAccount("Secret123"));
        RecordedRequest req = server.takeRequest();

        assertEquals("DELETE", req.getMethod());
        assertEquals("/api/v1/auth/me", req.getPath());
        assertTrue(req.getBody().readUtf8().contains("\"password\":\"Secret123\""));
        assertEquals(Resource.Status.SUCCESS, res.getStatus());
        assertFalse(ApiClient.isLoggedIn());
    }

    @Test
    public void deleteMyAccount_googleOnlyAccountSupportsGoogleIdTokenWithoutPassword() throws Exception {
        ApiClient.saveTokens("acc-g", "ref-g");
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"message\":\"Tài khoản đã được xóa\"}"));

        Resource<String> res = awaitTerminal(repo.deleteMyAccount(null, "google-id-token-abc"));
        RecordedRequest req = server.takeRequest();

        assertEquals("DELETE", req.getMethod());
        assertEquals("/api/v1/auth/me", req.getPath());
        String body = req.getBody().readUtf8();
        assertTrue(body.contains("\"googleIdToken\":\"google-id-token-abc\""));
        assertFalse(body.contains("\"password\""));
        assertEquals(Resource.Status.SUCCESS, res.getStatus());
        assertFalse(ApiClient.isLoggedIn());
    }

    @Test
    public void updateProfile_includesOptionalCurrentPassword() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":{\"id\":7,\"email\":\"new@vsat.vn\",\"fullName\":\"Nguyen A\",\"role\":\"STUDENT\"}}"));

        UpdateProfileRequest request = new UpdateProfileRequest("Nguyen A", "new@vsat.vn", "0909123456", "OldPass1");
        Resource<UserProfile> res = awaitTerminal(repo.updateProfile(request));
        RecordedRequest req = server.takeRequest();

        assertEquals("PUT", req.getMethod());
        assertEquals("/api/v1/auth/me", req.getPath());
        String body = req.getBody().readUtf8();
        assertTrue(body.contains("\"currentPassword\":\"OldPass1\""));
        assertTrue(body.contains("\"email\":\"new@vsat.vn\""));
        assertEquals(Resource.Status.SUCCESS, res.getStatus());
    }

    private static <T> Resource<T> awaitTerminal(LiveData<Resource<T>> liveData) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Resource<T>> holder = new AtomicReference<>();
        liveData.observeForever(res -> {
            if (res != null && res.getStatus() != Resource.Status.LOADING) {
                holder.set(res);
                latch.countDown();
            }
        });
        assertTrue("LiveData did not emit terminal state in time", latch.await(5, TimeUnit.SECONDS));
        return holder.get();
    }

    private static final class InMemorySharedPreferences implements SharedPreferences {
        private final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String key, String defValue) {
            Object v = map.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Override public Set<String> getStringSet(String key, Set<String> defValues) { return defValues; }
        @Override public int getInt(String key, int defValue) { return defValue; }
        @Override public long getLong(String key, long defValue) {
            Object v = map.get(key);
            return v instanceof Long ? (Long) v : defValue;
        }
        @Override public float getFloat(String key, float defValue) { return defValue; }
        @Override public boolean getBoolean(String key, boolean defValue) { return defValue; }
        @Override public boolean contains(String key) { return map.containsKey(key); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}

        @Override
        public Editor edit() {
            return new Editor() {
                private boolean clearRequested = false;
                private final Map<String, Object> pending = new HashMap<>();

                @Override public Editor putString(String key, String value) { pending.put(key, value); return this; }
                @Override public Editor putStringSet(String key, Set<String> values) { return this; }
                @Override public Editor putInt(String key, int value) { pending.put(key, value); return this; }
                @Override public Editor putLong(String key, long value) { pending.put(key, value); return this; }
                @Override public Editor putFloat(String key, float value) { pending.put(key, value); return this; }
                @Override public Editor putBoolean(String key, boolean value) { pending.put(key, value); return this; }
                @Override public Editor remove(String key) { pending.put(key, null); return this; }
                @Override public Editor clear() { clearRequested = true; return this; }
                @Override public boolean commit() { apply(); return true; }
                @Override public void apply() {
                    if (clearRequested) map.clear();
                    for (Map.Entry<String, Object> e : pending.entrySet()) {
                        if (e.getValue() == null) map.remove(e.getKey());
                        else map.put(e.getKey(), e.getValue());
                    }
                }
            };
        }
    }
}
