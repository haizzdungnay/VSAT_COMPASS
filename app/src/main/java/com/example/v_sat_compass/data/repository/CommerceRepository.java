package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.CommerceApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.commerce.CreatePaymentOrderRequest;
import com.example.v_sat_compass.data.model.commerce.PackageSummaryResponse;
import com.example.v_sat_compass.data.model.commerce.PaymentOrderResponse;

import java.util.Collections;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Repository wrapping {@link CommerceApi} for package listings and VietQR payment order lifecycle.
 */
public class CommerceRepository {

    private final CommerceApi api;

    public CommerceRepository() {
        this(ApiClient.getClient().create(CommerceApi.class));
    }

    public CommerceRepository(CommerceApi api) {
        this.api = api;
    }

    public interface CommerceCallback<T> {
        void onSuccess(T data);
        void onError(String message);
    }

    public void getPackages(CommerceCallback<List<PackageSummaryResponse>> callback) {
        ApiCallHelper.enqueueSimple(
                api.getPackages(),
                false,
                "Không tải được danh sách gói luyện thi.",
                "Không tải được danh sách gói luyện thi.",
                list -> callback.onSuccess(list != null ? list : Collections.emptyList()),
                callback::onError
        );
    }

    public void createOrder(
            CreatePaymentOrderRequest request,
            CommerceCallback<PaymentOrderResponse> callback
    ) {
        ApiCallHelper.enqueueSimple(
                api.createOrder(request),
                true,
                "Không tạo được đơn thanh toán",
                "Lỗi mạng khi tạo đơn thanh toán",
                callback::onSuccess,
                callback::onError
        );
    }

    public void getOrderStatus(String orderCode, CommerceCallback<PaymentOrderResponse> callback) {
        ApiCallHelper.enqueueSimple(
                api.getOrderStatus(orderCode),
                true,
                "Không kiểm tra được trạng thái đơn",
                "Lỗi mạng khi kiểm tra thanh toán",
                callback::onSuccess,
                callback::onError
        );
    }

    public void cancelOrder(String orderCode, CommerceCallback<PaymentOrderResponse> callback) {
        api.cancelOrder(orderCode).enqueue(new Callback<ApiResponse<PaymentOrderResponse>>() {
            @Override
            public void onResponse(
                    Call<ApiResponse<PaymentOrderResponse>> call,
                    Response<ApiResponse<PaymentOrderResponse>> response
            ) {
                if (isCancelResponseSuccessful(response)) {
                    ApiResponse<PaymentOrderResponse> body = response.body();
                    callback.onSuccess(body != null ? body.getData() : null);
                } else {
                    callback.onError(ApiErrorParser.extractMessage(
                            response, "Không thể hủy đơn thanh toán"));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<PaymentOrderResponse>> call, Throwable t) {
                callback.onError("Không thể hủy đơn lúc này");
            }
        });
    }

    public static boolean isCancelResponseSuccessful(Response<ApiResponse<PaymentOrderResponse>> response) {
        if (response == null || !response.isSuccessful()) {
            return false;
        }
        ApiResponse<PaymentOrderResponse> body = response.body();
        return body == null || body.isSuccess();
    }
}
