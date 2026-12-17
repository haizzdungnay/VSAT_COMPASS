package com.example.v_sat_compass.data.api;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.commerce.CreatePaymentOrderRequest;
import com.example.v_sat_compass.data.model.commerce.PackageSummaryResponse;
import com.example.v_sat_compass.data.model.commerce.PaymentOrderResponse;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;

public interface CommerceApi {

    @GET("packages")
    Call<ApiResponse<List<PackageSummaryResponse>>> getPackages();

    @POST("payments/orders")
    Call<ApiResponse<PaymentOrderResponse>> createOrder(@Body CreatePaymentOrderRequest request);

    @GET("payments/orders/{orderCode}")
    Call<ApiResponse<PaymentOrderResponse>> getOrderStatus(@Path("orderCode") String orderCode);

    @POST("payments/orders/{orderCode}/cancel")
    Call<ApiResponse<PaymentOrderResponse>> cancelOrder(@Path("orderCode") String orderCode);
}
