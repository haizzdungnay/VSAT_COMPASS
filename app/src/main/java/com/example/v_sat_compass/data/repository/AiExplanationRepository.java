package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.AiApi;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.AiExplainRequest;
import com.example.v_sat_compass.data.model.AiExplainResponse;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AiExplanationRepository {

    private final AiApi api;
    private final Gson gson = new Gson();

    public AiExplanationRepository() {
        this(ApiClient.getClient().create(AiApi.class));
    }

    public AiExplanationRepository(AiApi api) {
        this.api = api;
    }

    public interface ExplainCallback {
        void onSuccess(AiExplainResponse response);
        void onError(String message);
    }

    public void explain(long questionId, Long selectedOptionId, ExplainCallback callback) {
        explain(questionId, selectedOptionId, null, null, callback);
    }

    public void explain(long questionId, Long selectedOptionId, String mode, String studentAnswerSummary, ExplainCallback callback) {
        api.explain(new AiExplainRequest(questionId, selectedOptionId, mode, studentAnswerSummary))
                .enqueue(new Callback<ApiResponse<AiExplainResponse>>() {
                    @Override
                    public void onResponse(Call<ApiResponse<AiExplainResponse>> call,
                                           Response<ApiResponse<AiExplainResponse>> response) {
                        if (response.isSuccessful()) {
                            ApiResponse<AiExplainResponse> body = response.body();
                            if (body != null && body.isSuccess() && body.getData() != null) {
                                callback.onSuccess(body.getData());
                                return;
                            }
                            callback.onError("AI chưa trả về nội dung");
                            return;
                        }
                        callback.onError(toFriendlyMessage(response));
                    }

                    @Override
                    public void onFailure(Call<ApiResponse<AiExplainResponse>> call, Throwable t) {
                        callback.onError("Không thể kết nối đến AI — vui lòng kiểm tra mạng");
                    }
                });
    }

    /**
     * Map HTTP error responses to user-friendly Vietnamese messages.
     * 401/403 = auth/role issue (different from a network problem).
     * 503    = AI service not configured on the backend.
     * 5xx    = backend problem.
     */
    private String toFriendlyMessage(Response<?> response) {
        ApiResponse<?> errorBody = parseErrorBody(response);
        String serverMessage = errorMessage(errorBody);
        int status = response.code();
        String code = errorCode(errorBody);

        if (status == 401) {
            return serverMessage != null
                    ? "Phiên đăng nhập hết hạn: " + serverMessage
                    : "Phiên đăng nhập hết hạn — vui lòng đăng nhập lại";
        }
        if (status == 403) {
            return serverMessage != null
                    ? "Tài khoản không có quyền: " + serverMessage
                    : "Tài khoản hiện tại không có quyền dùng AI";
        }
        if ("AI_NOT_CONFIGURED".equalsIgnoreCase(code) || status == 503) {
            return "AI chưa được cấu hình trên máy chủ";
        }
        if (status >= 500) {
            return "Máy chủ lỗi (HTTP " + status + ") — vui lòng thử lại sau";
        }
        return "Không lấy được giải thích AI (HTTP " + status + ")";
    }

    private ApiResponse<?> parseErrorBody(Response<?> response) {
        if (response.errorBody() == null) {
            return null;
        }
        try {
            return gson.fromJson(response.errorBody().string(), ApiResponse.class);
        } catch (IOException | JsonSyntaxException ignored) {
            return null;
        }
    }

    private static String errorCode(ApiResponse<?> response) {
        return response != null && response.getError() != null
                ? response.getError().getCode()
                : null;
    }

    private static String errorMessage(ApiResponse<?> response) {
        if (response == null || response.getError() == null) return null;
        return response.getError().getMessage();
    }
}
