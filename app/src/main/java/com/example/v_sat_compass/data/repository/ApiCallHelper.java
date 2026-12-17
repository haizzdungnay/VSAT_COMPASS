package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.model.ApiResponse;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Unified Retrofit {@link ApiResponse} enqueue helper eliminating duplicated callback,
 * envelope validation, and HTTP/network error mapping boilerplate across repositories.
 */
public final class ApiCallHelper {

    public static final String CODE_NETWORK_FAILURE = "NETWORK_FAILURE";
    public static final String MSG_INVALID_SERVER_RESPONSE = "Empty or invalid server response";

    public enum ErrorKind {
        HTTP,
        SERVER,
        NETWORK
    }

    public interface SuccessHandler<T> {
        void onSuccess(T data);
    }

    public interface ErrorHandler<E> {
        void onError(E error);
    }

    public interface ErrorFactory<E> {
        E create(ErrorKind kind, int statusCode, String code, String message);
    }

    public interface SimpleErrorHandler {
        void onError(String message);
    }

    private ApiCallHelper() {}

    public static <T, E> void enqueue(
            Call<ApiResponse<T>> call,
            boolean requireNonNullData,
            SuccessHandler<T> onSuccess,
            ErrorFactory<E> errorFactory,
            ErrorHandler<E> onError
    ) {
        call.enqueue(new Callback<ApiResponse<T>>() {
            @Override
            public void onResponse(Call<ApiResponse<T>> call, Response<ApiResponse<T>> response) {
                if (response.isSuccessful()) {
                    ApiResponse<T> body = response.body();
                    if (body != null && body.isSuccess()
                            && (!requireNonNullData || body.getData() != null)) {
                        onSuccess.onSuccess(body.getData());
                    } else {
                        ApiErrorParser.ParsedApiError parsed = ApiErrorParser.parseBodyError(
                                body, response.code(), MSG_INVALID_SERVER_RESPONSE);
                        onError.onError(errorFactory.create(
                                ErrorKind.SERVER,
                                response.code(),
                                parsed.getCode(),
                                parsed.getMessage()
                        ));
                    }
                    return;
                }

                ApiErrorParser.ParsedApiError parsed = ApiErrorParser.parseResponse(
                        response, "HTTP " + response.code());
                ErrorKind kind = parsed.isServerError() ? ErrorKind.SERVER : ErrorKind.HTTP;
                onError.onError(errorFactory.create(
                        kind,
                        response.code(),
                        parsed.getCode(),
                        parsed.getMessage()
                ));
            }

            @Override
            public void onFailure(Call<ApiResponse<T>> call, Throwable t) {
                onError.onError(errorFactory.create(
                        ErrorKind.NETWORK,
                        0,
                        CODE_NETWORK_FAILURE,
                        t != null ? t.getMessage() : null
                ));
            }
        });
    }

    public static <T> void enqueueSimple(
            Call<ApiResponse<T>> call,
            boolean requireNonNullData,
            String fallbackError,
            String defaultNetworkError,
            SuccessHandler<T> onSuccess,
            SimpleErrorHandler onError
    ) {
        call.enqueue(new Callback<ApiResponse<T>>() {
            @Override
            public void onResponse(Call<ApiResponse<T>> call, Response<ApiResponse<T>> response) {
                if (response.isSuccessful()) {
                    ApiResponse<T> body = response.body();
                    if (body != null && body.isSuccess()
                            && (!requireNonNullData || body.getData() != null)) {
                        onSuccess.onSuccess(body.getData());
                        return;
                    }
                }
                onError.onError(ApiErrorParser.extractMessage(response, fallbackError));
            }

            @Override
            public void onFailure(Call<ApiResponse<T>> call, Throwable t) {
                onError.onError(ApiErrorParser.safeNetworkMessage(t, defaultNetworkError));
            }
        });
    }
}
