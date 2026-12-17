package com.example.v_sat_compass.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.repository.ApiCallHelper.ErrorKind;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.GET;

public class ApiCallHelperTest {

    private static final String FALLBACK_ERROR = "Yêu cầu thất bại, vui lòng thử lại";
    private static final String DEFAULT_NETWORK_ERROR = "Lỗi kết nối mạng";

    private interface TestApi {
        @GET("resource")
        Call<ApiResponse<String>> fetch();
    }

    private static final class CapturedError {
        final ErrorKind kind;
        final int statusCode;
        final String code;
        final String message;

        CapturedError(ErrorKind kind, int statusCode, String code, String message) {
            this.kind = kind;
            this.statusCode = statusCode;
            this.code = code;
            this.message = message;
        }
    }

    private static final class Outcome<T, E> {
        final boolean succeeded;
        final T data;
        final E error;

        Outcome(boolean succeeded, T data, E error) {
            this.succeeded = succeeded;
            this.data = data;
            this.error = error;
        }
    }

    private static final class ImmediateCall<T> implements Call<T> {
        private final Response<T> response;
        private final Throwable failure;
        private boolean executed;
        private boolean canceled;

        private ImmediateCall(Response<T> response, Throwable failure) {
            this.response = response;
            this.failure = failure;
        }

        static <T> ImmediateCall<T> ofResponse(Response<T> response) {
            return new ImmediateCall<>(response, null);
        }

        static <T> ImmediateCall<T> ofFailure(Throwable failure) {
            return new ImmediateCall<>(null, failure);
        }

        @Override
        public Response<T> execute() throws IOException {
            executed = true;
            if (failure instanceof IOException) {
                throw (IOException) failure;
            }
            if (failure != null) {
                throw new IOException(failure);
            }
            return response;
        }

        @Override
        public void enqueue(Callback<T> callback) {
            executed = true;
            if (failure != null) {
                callback.onFailure(this, failure);
            } else {
                callback.onResponse(this, response);
            }
        }

        @Override
        public boolean isExecuted() {
            return executed;
        }

        @Override
        public void cancel() {
            canceled = true;
        }

        @Override
        public boolean isCanceled() {
            return canceled;
        }

        @Override
        public Call<T> clone() {
            return new ImmediateCall<>(response, failure);
        }

        @Override
        public Request request() {
            return new Request.Builder().url("http://localhost/api/v1/resource").build();
        }

        @Override
        public Timeout timeout() {
            return Timeout.NONE;
        }
    }

    private MockWebServer server;
    private TestApi api;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        api = new Retrofit.Builder()
                .baseUrl(server.url("/api/v1/"))
                .client(new OkHttpClient.Builder().build())
                .callbackExecutor(Runnable::run)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(TestApi.class);
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void enqueue_http200SuccessWithData_invokesOnSuccess() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":\"payload-ok\"}"));

        Outcome<String, CapturedError> outcome = awaitEnqueue(api.fetch(), true);

        assertTrue(outcome.succeeded);
        assertEquals("payload-ok", outcome.data);
        assertNull(outcome.error);
    }

    @Test
    public void enqueueSimple_http200SuccessWithData_invokesOnSuccess() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":\"simple-ok\"}"));

        Outcome<String, String> outcome = awaitEnqueueSimple(api.fetch(), true);

        assertTrue(outcome.succeeded);
        assertEquals("simple-ok", outcome.data);
        assertNull(outcome.error);
    }

    @Test
    public void enqueue_http200SuccessWithNullData_respectsRequireNonNullData() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":null}"));

        Outcome<String, CapturedError> allowed = awaitEnqueue(api.fetch(), false);
        assertTrue(allowed.succeeded);
        assertNull(allowed.data);
        assertNull(allowed.error);

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":null}"));

        Outcome<String, CapturedError> rejected = awaitEnqueue(api.fetch(), true);
        assertFalse(rejected.succeeded);
        assertNotNull(rejected.error);
        assertEquals(ErrorKind.SERVER, rejected.error.kind);
        assertEquals(200, rejected.error.statusCode);
        assertNull(rejected.error.code);
        assertEquals(ApiCallHelper.MSG_INVALID_SERVER_RESPONSE, rejected.error.message);
    }

    @Test
    public void enqueueSimple_http200SuccessWithNullData_respectsRequireNonNullData() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":null}"));

        Outcome<String, String> allowed = awaitEnqueueSimple(api.fetch(), false);
        assertTrue(allowed.succeeded);
        assertNull(allowed.data);
        assertNull(allowed.error);

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":null}"));

        Outcome<String, String> rejected = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(rejected.succeeded);
        assertEquals(FALLBACK_ERROR, rejected.error);
    }

    @Test
    public void enqueue_http200SuccessFalse_extractsNestedErrorAndTopLevelMessage() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":false,\"error\":{\"code\":\"QUOTA_EXCEEDED\",\"message\":\"Hết lượt hôm nay\"}}"));

        Outcome<String, CapturedError> nested = awaitEnqueue(api.fetch(), false);
        assertFalse(nested.succeeded);
        assertNotNull(nested.error);
        assertEquals(ErrorKind.SERVER, nested.error.kind);
        assertEquals(200, nested.error.statusCode);
        assertEquals("QUOTA_EXCEEDED", nested.error.code);
        assertEquals("Hết lượt hôm nay", nested.error.message);

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":false,\"message\":\"Thông báo từ root\",\"error\":{\"code\":\"ROOT_FALLBACK\"}}"));

        Outcome<String, CapturedError> hybrid = awaitEnqueue(api.fetch(), false);
        assertFalse(hybrid.succeeded);
        assertNotNull(hybrid.error);
        assertEquals(ErrorKind.SERVER, hybrid.error.kind);
        assertEquals(200, hybrid.error.statusCode);
        assertEquals("ROOT_FALLBACK", hybrid.error.code);
        assertEquals("Thông báo từ root", hybrid.error.message);

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":false,\"code\":\"INVALID_STATE\",\"message\":\"Trạng thái không hợp lệ\"}"));

        Outcome<String, CapturedError> topLevel = awaitEnqueue(api.fetch(), true);
        assertFalse(topLevel.succeeded);
        assertNotNull(topLevel.error);
        assertEquals(ErrorKind.SERVER, topLevel.error.kind);
        assertEquals(200, topLevel.error.statusCode);
        assertEquals("Trạng thái không hợp lệ", topLevel.error.message);
    }

    @Test
    public void enqueueSimple_http200SuccessFalse_extractsNestedErrorAndTopLevelMessage() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":false,\"error\":{\"code\":\"QUOTA_EXCEEDED\",\"message\":\"Hết lượt hôm nay\"}}"));

        Outcome<String, String> nested = awaitEnqueueSimple(api.fetch(), false);
        assertFalse(nested.succeeded);
        assertEquals("Hết lượt hôm nay", nested.error);

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":false,\"code\":\"INVALID_STATE\",\"message\":\"Trạng thái không hợp lệ\"}"));

        Outcome<String, String> topLevel = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(topLevel.succeeded);
        assertEquals("Trạng thái không hợp lệ", topLevel.error);
    }

    @Test
    public void enqueue_http4xx_mapsToHttpErrorKindFor400_403_409() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(400)
                .setBody("{\"success\":false,\"code\":\"INVALID_INPUT\",\"message\":\"Dữ liệu không hợp lệ\"}"));
        Outcome<String, CapturedError> res400 = awaitEnqueue(api.fetch(), true);
        assertFalse(res400.succeeded);
        assertNotNull(res400.error);
        assertEquals(ErrorKind.HTTP, res400.error.kind);
        assertEquals(400, res400.error.statusCode);
        assertEquals("INVALID_INPUT", res400.error.code);
        assertEquals("Dữ liệu không hợp lệ", res400.error.message);

        server.enqueue(new MockResponse()
                .setResponseCode(403)
                .setBody("{\"error\":{\"code\":\"FORBIDDEN\",\"message\":\"Không có quyền truy cập\"}}"));
        Outcome<String, CapturedError> res403 = awaitEnqueue(api.fetch(), true);
        assertFalse(res403.succeeded);
        assertNotNull(res403.error);
        assertEquals(ErrorKind.HTTP, res403.error.kind);
        assertEquals(403, res403.error.statusCode);
        assertEquals("FORBIDDEN", res403.error.code);
        assertEquals("Không có quyền truy cập", res403.error.message);

        server.enqueue(new MockResponse()
                .setResponseCode(409)
                .setBody("{\"error\":{\"code\":\"VERSION_CONFLICT\",\"message\":\"Bản ghi đã thay đổi\"}}"));
        Outcome<String, CapturedError> res409 = awaitEnqueue(api.fetch(), true);
        assertFalse(res409.succeeded);
        assertNotNull(res409.error);
        assertEquals(ErrorKind.HTTP, res409.error.kind);
        assertEquals(409, res409.error.statusCode);
        assertEquals("VERSION_CONFLICT", res409.error.code);
        assertEquals("Bản ghi đã thay đổi", res409.error.message);
    }

    @Test
    public void enqueueSimple_http4xx_extractsErrorMessagesFor400_403_409() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(400)
                .setBody("{\"success\":false,\"code\":\"INVALID_INPUT\",\"message\":\"Dữ liệu không hợp lệ\"}"));
        Outcome<String, String> res400 = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(res400.succeeded);
        assertEquals("Dữ liệu không hợp lệ", res400.error);

        server.enqueue(new MockResponse()
                .setResponseCode(403)
                .setBody("{\"error\":{\"code\":\"FORBIDDEN\",\"message\":\"Không có quyền truy cập\"}}"));
        Outcome<String, String> res403 = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(res403.succeeded);
        assertEquals("Không có quyền truy cập", res403.error);

        server.enqueue(new MockResponse()
                .setResponseCode(409)
                .setBody("{\"error\":{\"code\":\"VERSION_CONFLICT\",\"message\":\"Bản ghi đã thay đổi\"}}"));
        Outcome<String, String> res409 = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(res409.succeeded);
        assertEquals("Bản ghi đã thay đổi", res409.error);
    }

    @Test
    public void enqueue_http5xx_mapsToServerKindAndNeverLeaksHtml() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(500)
                .setBody("{\"error\":{\"code\":\"INTERNAL_ERROR\",\"message\":\"Lỗi máy chủ nội bộ\"}}"));
        Outcome<String, CapturedError> res500 = awaitEnqueue(api.fetch(), true);
        assertFalse(res500.succeeded);
        assertNotNull(res500.error);
        assertEquals(ErrorKind.SERVER, res500.error.kind);
        assertEquals(500, res500.error.statusCode);
        assertEquals("INTERNAL_ERROR", res500.error.code);
        assertEquals("Lỗi máy chủ nội bộ", res500.error.message);

        String html502 = "<!DOCTYPE html><html><head><title>502 Bad Gateway</title></head>"
                + "<body><h1>502 Bad Gateway</h1><hr>nginx</body></html>";
        server.enqueue(new MockResponse()
                .setResponseCode(502)
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(html502));
        Outcome<String, CapturedError> res502 = awaitEnqueue(api.fetch(), true);
        assertFalse(res502.succeeded);
        assertNotNull(res502.error);
        assertEquals(ErrorKind.SERVER, res502.error.kind);
        assertEquals(502, res502.error.statusCode);
        assertNull(res502.error.code);
        assertEquals("HTTP 502", res502.error.message);
        assertFalse(res502.error.message.contains("<html"));
        assertFalse(res502.error.message.contains("nginx"));
    }

    @Test
    public void enqueueSimple_http5xx_mapsJsonAndNeverLeaksHtml() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(500)
                .setBody("{\"error\":{\"code\":\"INTERNAL_ERROR\",\"message\":\"Lỗi máy chủ nội bộ\"}}"));
        Outcome<String, String> res500 = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(res500.succeeded);
        assertEquals("Lỗi máy chủ nội bộ", res500.error);

        String html502 = "<!DOCTYPE html><html><head><title>502 Bad Gateway</title></head>"
                + "<body><h1>502 Bad Gateway</h1><hr>nginx</body></html>";
        server.enqueue(new MockResponse()
                .setResponseCode(502)
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(html502));
        Outcome<String, String> res502 = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(res502.succeeded);
        assertEquals(FALLBACK_ERROR, res502.error);
        assertFalse(res502.error.contains("<html"));
        assertFalse(res502.error.contains("nginx"));
    }

    @Test
    public void enqueueAndEnqueueSimple_nullResponseBody_emitsInvalidServerResponseOrFallback() throws Exception {
        Call<ApiResponse<String>> nullBody200 = ImmediateCall.ofResponse(Response.success(null));
        Outcome<String, CapturedError> enqueueNull = awaitEnqueue(nullBody200, false);
        assertFalse(enqueueNull.succeeded);
        assertNotNull(enqueueNull.error);
        assertEquals(ErrorKind.SERVER, enqueueNull.error.kind);
        assertEquals(200, enqueueNull.error.statusCode);
        assertNull(enqueueNull.error.code);
        assertEquals(ApiCallHelper.MSG_INVALID_SERVER_RESPONSE, enqueueNull.error.message);

        Outcome<String, String> simpleNull = awaitEnqueueSimple(nullBody200.clone(), false);
        assertFalse(simpleNull.succeeded);
        assertEquals(FALLBACK_ERROR, simpleNull.error);

        server.enqueue(new MockResponse().setResponseCode(204));
        Outcome<String, CapturedError> enqueue204 = awaitEnqueue(api.fetch(), false);
        assertFalse(enqueue204.succeeded);
        assertNotNull(enqueue204.error);
        assertEquals(ErrorKind.SERVER, enqueue204.error.kind);
        assertEquals(204, enqueue204.error.statusCode);
        assertEquals(ApiCallHelper.MSG_INVALID_SERVER_RESPONSE, enqueue204.error.message);

        server.enqueue(new MockResponse().setResponseCode(204));
        Outcome<String, String> simple204 = awaitEnqueueSimple(api.fetch(), false);
        assertFalse(simple204.succeeded);
        assertEquals(FALLBACK_ERROR, simple204.error);
    }

    @Test
    public void enqueue_networkIoException_mapsToNetworkFailure() throws Exception {
        Call<ApiResponse<String>> ioCall = ImmediateCall.ofFailure(new IOException("Connection reset"));
        Outcome<String, CapturedError> withMsg = awaitEnqueue(ioCall, true);
        assertFalse(withMsg.succeeded);
        assertNotNull(withMsg.error);
        assertEquals(ErrorKind.NETWORK, withMsg.error.kind);
        assertEquals(0, withMsg.error.statusCode);
        assertEquals(ApiCallHelper.CODE_NETWORK_FAILURE, withMsg.error.code);
        assertEquals("Connection reset", withMsg.error.message);

        Call<ApiResponse<String>> nullMsgCall = ImmediateCall.ofFailure(new IOException((String) null));
        Outcome<String, CapturedError> withoutMsg = awaitEnqueue(nullMsgCall, true);
        assertFalse(withoutMsg.succeeded);
        assertNotNull(withoutMsg.error);
        assertEquals(ErrorKind.NETWORK, withoutMsg.error.kind);
        assertEquals(0, withoutMsg.error.statusCode);
        assertEquals(ApiCallHelper.CODE_NETWORK_FAILURE, withoutMsg.error.code);
        assertNull(withoutMsg.error.message);

        server.shutdown();
        Outcome<String, CapturedError> realNetFailure = awaitEnqueue(api.fetch(), true);
        assertFalse(realNetFailure.succeeded);
        assertNotNull(realNetFailure.error);
        assertEquals(ErrorKind.NETWORK, realNetFailure.error.kind);
        assertEquals(0, realNetFailure.error.statusCode);
        assertEquals(ApiCallHelper.CODE_NETWORK_FAILURE, realNetFailure.error.code);
        assertNotNull(realNetFailure.error.message);
    }

    @Test
    public void enqueueSimple_networkIoException_usesSafeMessageOrDefault() throws Exception {
        Call<ApiResponse<String>> withMsgCall = ImmediateCall.ofFailure(new IOException("  Timeout  "));
        Outcome<String, String> withMsg = awaitEnqueueSimple(withMsgCall, true);
        assertFalse(withMsg.succeeded);
        assertEquals("Timeout", withMsg.error);

        Call<ApiResponse<String>> blankMsgCall = ImmediateCall.ofFailure(new IOException("   "));
        Outcome<String, String> blankMsg = awaitEnqueueSimple(blankMsgCall, true);
        assertFalse(blankMsg.succeeded);
        assertEquals(DEFAULT_NETWORK_ERROR, blankMsg.error);

        Call<ApiResponse<String>> nullMsgCall = ImmediateCall.ofFailure(new IOException((String) null));
        Outcome<String, String> nullMsg = awaitEnqueueSimple(nullMsgCall, true);
        assertFalse(nullMsg.succeeded);
        assertEquals(DEFAULT_NETWORK_ERROR, nullMsg.error);

        server.shutdown();
        Outcome<String, String> realNetFailure = awaitEnqueueSimple(api.fetch(), true);
        assertFalse(realNetFailure.succeeded);
        assertNotNull(realNetFailure.error);
        assertFalse(realNetFailure.error.trim().isEmpty());
    }

    private Outcome<String, CapturedError> awaitEnqueue(
            Call<ApiResponse<String>> call,
            boolean requireNonNullData
    ) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        AtomicReference<String> dataRef = new AtomicReference<>();
        AtomicReference<CapturedError> errorRef = new AtomicReference<>();

        ApiCallHelper.enqueue(
                call,
                requireNonNullData,
                data -> {
                    succeeded.set(true);
                    dataRef.set(data);
                    latch.countDown();
                },
                CapturedError::new,
                error -> {
                    errorRef.set(error);
                    latch.countDown();
                }
        );

        assertTrue("ApiCallHelper.enqueue did not complete in time", latch.await(5, TimeUnit.SECONDS));
        return new Outcome<>(succeeded.get(), dataRef.get(), errorRef.get());
    }

    private Outcome<String, String> awaitEnqueueSimple(
            Call<ApiResponse<String>> call,
            boolean requireNonNullData
    ) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        AtomicReference<String> dataRef = new AtomicReference<>();
        AtomicReference<String> errorRef = new AtomicReference<>();

        ApiCallHelper.enqueueSimple(
                call,
                requireNonNullData,
                FALLBACK_ERROR,
                DEFAULT_NETWORK_ERROR,
                data -> {
                    succeeded.set(true);
                    dataRef.set(data);
                    latch.countDown();
                },
                error -> {
                    errorRef.set(error);
                    latch.countDown();
                }
        );

        assertTrue("ApiCallHelper.enqueueSimple did not complete in time", latch.await(5, TimeUnit.SECONDS));
        return new Outcome<>(succeeded.get(), dataRef.get(), errorRef.get());
    }
}
