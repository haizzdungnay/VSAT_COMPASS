package com.example.v_sat_compass.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.commerce.CreatePaymentOrderRequest;
import com.example.v_sat_compass.data.model.commerce.PackageSummaryResponse;
import com.example.v_sat_compass.data.model.commerce.PaymentOrderResponse;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.List;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class CommerceApiContractTest {

    private MockWebServer server;
    private CommerceApi commerceApi;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(server.url("/api/v1/"))
                .client(new OkHttpClient.Builder().build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
        commerceApi = retrofit.create(CommerceApi.class);
    }

    @After
    public void tearDown() throws IOException {
        if (server != null) {
            server.shutdown();
        }
    }

    @Test
    public void getPackages_deserializesBigDecimalPricesAndMetadata() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":[{"
                        + "\"id\":12,\"code\":\"COMBO-VSAT-30\",\"name\":\"Gói 30 Đề V-SAT\","
                        + "\"description\":\"Mở khóa toàn bộ đề thi thử\",\"packageType\":\"COMBO_PACK\","
                        + "\"price\":199000.00,\"originalPrice\":299000.00,"
                        + "\"examCount\":30,\"durationDays\":90,\"aiDailyQuota\":20,\"isActive\":true"
                        + "}]}"));

        Response<ApiResponse<List<PackageSummaryResponse>>> resp = commerceApi.getPackages().execute();
        RecordedRequest req = server.takeRequest();

        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/packages", req.getPath());
        assertTrue(resp.isSuccessful());
        assertNotNull(resp.body());
        assertEquals(1, resp.body().getData().size());

        PackageSummaryResponse pkg = resp.body().getData().get(0);
        assertEquals(Long.valueOf(12L), pkg.getId());
        assertEquals("COMBO-VSAT-30", pkg.getCode());
        assertEquals(Long.valueOf(199000L), pkg.getPrice());
        assertEquals(Long.valueOf(299000L), pkg.getOriginalPrice());
        assertEquals(Integer.valueOf(30), pkg.getExamCount());
        assertTrue(pkg.isActive());
    }

    @Test
    public void createOrder_forExam_returnsVietQrPayload() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .setBody("{\"success\":true,\"message\":\"Đã tạo đơn thanh toán VietQR\",\"data\":{"
                        + "\"transactionId\":101,\"orderCode\":\"VSAT20261216001\","
                        + "\"amount\":50000.00,\"status\":\"PENDING\",\"examId\":7,"
                        + "\"itemName\":\"Đề thi thử Toán V-SAT #7\","
                        + "\"bankCode\":\"MB\",\"accountNumber\":\"0987654321\","
                        + "\"accountName\":\"VSAT COMPASS\",\"transferContent\":\"VSAT20261216001\","
                        + "\"qrImageUrl\":\"https://img.vietqr.io/image/MB-0987654321-compact2.png\""
                        + "}}"));

        Response<ApiResponse<PaymentOrderResponse>> resp =
                commerceApi.createOrder(CreatePaymentOrderRequest.forExam(7L)).execute();
        RecordedRequest req = server.takeRequest();

        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/payments/orders", req.getPath());
        assertTrue(req.getBody().readUtf8().contains("\"examId\":7"));

        assertTrue(resp.isSuccessful());
        PaymentOrderResponse order = resp.body().getData();
        assertNotNull(order);
        assertEquals("VSAT20261216001", order.getOrderCode());
        assertEquals(Long.valueOf(50000L), order.getAmount());
        assertEquals("MB", order.getBankCode());
        assertEquals("0987654321", order.getAccountNumber());
        assertTrue(order.isPending());
        assertFalse(order.isCompleted());
    }

    @Test
    public void getOrderStatus_andCancelOrder_followBackendContract() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":{"
                        + "\"orderCode\":\"VSAT20261216001\",\"status\":\"COMPLETED\",\"amount\":50000"
                        + "}}"));
        Response<ApiResponse<PaymentOrderResponse>> statusResp =
                commerceApi.getOrderStatus("VSAT20261216001").execute();
        RecordedRequest statusReq = server.takeRequest();

        assertEquals("GET", statusReq.getMethod());
        assertEquals("/api/v1/payments/orders/VSAT20261216001", statusReq.getPath());
        assertTrue(statusResp.isSuccessful());
        assertTrue(statusResp.body().getData().isCompleted());

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"message\":\"Đã hủy đơn thanh toán\",\"data\":{"
                        + "\"orderCode\":\"VSAT20261216002\",\"status\":\"FAILED\",\"amount\":50000"
                        + "}}"));
        Response<ApiResponse<PaymentOrderResponse>> cancelResp =
                commerceApi.cancelOrder("VSAT20261216002").execute();
        RecordedRequest cancelReq = server.takeRequest();

        assertEquals("POST", cancelReq.getMethod());
        assertEquals("/api/v1/payments/orders/VSAT20261216002/cancel", cancelReq.getPath());
        assertTrue(cancelResp.isSuccessful());
        assertEquals("FAILED", cancelResp.body().getData().getStatus());
    }
}
