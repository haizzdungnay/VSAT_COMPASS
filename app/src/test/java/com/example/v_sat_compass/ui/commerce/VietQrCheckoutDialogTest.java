package com.example.v_sat_compass.ui.commerce;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.commerce.PaymentOrderResponse;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.junit.Test;

import java.lang.reflect.Type;

import okhttp3.MediaType;
import okhttp3.ResponseBody;
import retrofit2.Response;

public class VietQrCheckoutDialogTest {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final Gson gson = new Gson();
    private final Type orderRespType = new TypeToken<ApiResponse<PaymentOrderResponse>>() {}.getType();

    @Test
    public void isCancelResponseSuccessful_returnsTrueFor2xxSuccessBody() {
        ApiResponse<PaymentOrderResponse> body = gson.fromJson(
                "{\"message\":\"Đã hủy đơn thanh toán\",\"data\":{\"orderCode\":\"VSAT001\",\"status\":\"FAILED\"}}",
                orderRespType);
        Response<ApiResponse<PaymentOrderResponse>> resp = Response.success(body);

        assertTrue(VietQrCheckoutDialog.isCancelResponseSuccessful(resp));
    }

    @Test
    public void isCancelResponseSuccessful_returnsFalseFor409Conflict_andExtractsServerError() {
        String conflictJson = "{\"error\":{\"code\":\"CONFLICT\","
                + "\"message\":\"Chỉ có thể hủy đơn hàng đang chờ thanh toán (hiện tại: COMPLETED)\"}}";
        Response<ApiResponse<PaymentOrderResponse>> resp = Response.error(
                409, ResponseBody.create(conflictJson, JSON));

        assertFalse(VietQrCheckoutDialog.isCancelResponseSuccessful(resp));
        assertEquals(
                "Chỉ có thể hủy đơn hàng đang chờ thanh toán (hiện tại: COMPLETED)",
                VietQrCheckoutDialog.extractError(resp, "Fallback"));
    }

    @Test
    public void isCancelResponseSuccessful_returnsFalseWhenApiBodyHasError() {
        ApiResponse<PaymentOrderResponse> body = gson.fromJson(
                "{\"error\":{\"code\":\"CONFLICT\",\"message\":\"Đơn hàng đã thanh toán\"}}",
                orderRespType);
        Response<ApiResponse<PaymentOrderResponse>> resp = Response.success(body);

        assertFalse(VietQrCheckoutDialog.isCancelResponseSuccessful(resp));
        assertEquals("Đơn hàng đã thanh toán", VietQrCheckoutDialog.extractError(resp, "Fallback"));
    }

    @Test
    public void extractError_fallsBackWhenErrorBodyIsNotJson() {
        Response<ApiResponse<PaymentOrderResponse>> resp = Response.error(
                500, ResponseBody.create("Internal Server Error", MediaType.get("text/plain")));

        assertEquals("Không thể hủy đơn thanh toán",
                VietQrCheckoutDialog.extractError(resp, "Không thể hủy đơn thanh toán"));
    }
}
