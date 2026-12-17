package com.example.v_sat_compass.ui.commerce;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.CommerceApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.commerce.CreatePaymentOrderRequest;
import com.example.v_sat_compass.data.model.commerce.PackageSummaryResponse;
import com.example.v_sat_compass.data.model.commerce.PaymentOrderResponse;
import com.example.v_sat_compass.util.AvatarLoader;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.List;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Native VietQR Checkout & Packages dialog for unlocking paid/package exams.
 */
public final class VietQrCheckoutDialog {

    private final AppCompatActivity activity;
    private final CommerceApi commerceApi;
    private final long examId;
    private final String examTitle;
    private final String pricingType;
    private final Long examPrice;
    private final Runnable onUnlocked;

    private AlertDialog dialog;
    private LinearLayout rootContainer;
    private PaymentOrderResponse activeOrder;

    private VietQrCheckoutDialog(
            AppCompatActivity activity,
            long examId,
            String examTitle,
            String pricingType,
            Long examPrice,
            Runnable onUnlocked
    ) {
        this.activity = activity;
        this.commerceApi = ApiClient.getClient().create(CommerceApi.class);
        this.examId = examId;
        this.examTitle = examTitle;
        this.pricingType = pricingType;
        this.examPrice = examPrice;
        this.onUnlocked = onUnlocked;
    }

    public static void show(
            AppCompatActivity activity,
            long examId,
            String examTitle,
            String pricingType,
            Long examPrice,
            Runnable onUnlocked
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        new VietQrCheckoutDialog(activity, examId, examTitle, pricingType, examPrice, onUnlocked).open();
    }

    private void open() {
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setBackgroundColor(ContextCompat.getColor(activity, R.color.background));
        rootContainer = new LinearLayout(activity);
        rootContainer.setOrientation(LinearLayout.VERTICAL);
        rootContainer.setPadding(dp(18), dp(14), dp(18), dp(14));
        scrollView.addView(rootContainer);

        dialog = new AlertDialog.Builder(activity)
                .setTitle("Mở khóa đề thi")
                .setView(scrollView)
                .setNegativeButton(R.string.btn_close, null)
                .create();
        dialog.show();

        renderOptionsStep();
    }

    private boolean isAlive() {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && dialog != null && dialog.isShowing();
    }

    private void renderOptionsStep() {
        if (!isAlive()) return;
        activeOrder = null;
        rootContainer.removeAllViews();

        TextView tvSubtitle = makeText(
                examTitle != null && !examTitle.trim().isEmpty()
                        ? "Chọn cách mở khóa cho \"" + examTitle.trim() + "\":"
                        : "Chọn hình thức thanh toán VietQR để mở khóa đề thi:",
                14, false, R.color.text_secondary);
        tvSubtitle.setPadding(0, 0, 0, dp(12));
        rootContainer.addView(tvSubtitle);

        // Single-exam purchase card if PAID with price > 0
        boolean allowSingleExam = !"PACKAGE".equalsIgnoreCase(pricingType) && examPrice != null && examPrice > 0L;
        if (allowSingleExam) {
            MaterialCardView singleCard = makeCard();
            LinearLayout content = new LinearLayout(activity);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(14), dp(12), dp(14), dp(12));
            singleCard.addView(content);

            content.addView(makeText("Mua lẻ đề thi này", 15, true, R.color.text_primary));
            TextView tvPrice = makeText(Exam.formatVnd(examPrice), 18, true, R.color.primary);
            tvPrice.setPadding(0, dp(4), 0, dp(8));
            content.addView(tvPrice);

            MaterialButton btnBuySingle = new MaterialButton(activity);
            btnBuySingle.setText("Thanh toán VietQR • " + Exam.formatVnd(examPrice));
            btnBuySingle.setAllCaps(false);
            btnBuySingle.setCornerRadius(dp(10));
            btnBuySingle.setOnClickListener(v -> createOrder(CreatePaymentOrderRequest.forExam(examId)));
            content.addView(btnBuySingle);

            rootContainer.addView(singleCard);
        }

        TextView tvPackagesHeader = makeText("Các gói luyện thi ưu đãi", 15, true, R.color.text_primary);
        tvPackagesHeader.setPadding(0, dp(8), 0, dp(8));
        rootContainer.addView(tvPackagesHeader);

        ProgressBar progress = new ProgressBar(activity);
        rootContainer.addView(progress);

        LinearLayout packagesContainer = new LinearLayout(activity);
        packagesContainer.setOrientation(LinearLayout.VERTICAL);
        rootContainer.addView(packagesContainer);

        commerceApi.getPackages().enqueue(new Callback<ApiResponse<List<PackageSummaryResponse>>>() {
            @Override
            public void onResponse(Call<ApiResponse<List<PackageSummaryResponse>>> call,
                                   Response<ApiResponse<List<PackageSummaryResponse>>> response) {
                if (!isAlive()) return;
                progress.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null
                        && !response.body().getData().isEmpty()) {
                    for (PackageSummaryResponse pkg : response.body().getData()) {
                        if (pkg != null && pkg.getId() != null) {
                            packagesContainer.addView(buildPackageCard(pkg));
                        }
                    }
                } else {
                    packagesContainer.addView(makeText(
                            "Hiện chưa có gói luyện thi nào khả dụng.", 13, false, R.color.text_secondary));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<List<PackageSummaryResponse>>> call, Throwable t) {
                if (!isAlive()) return;
                progress.setVisibility(View.GONE);
                packagesContainer.addView(makeText(
                        "Không tải được danh sách gói luyện thi.", 13, false, R.color.error));
            }
        });
    }

    private MaterialCardView buildPackageCard(PackageSummaryResponse pkg) {
        MaterialCardView card = makeCard();
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.addView(content);

        content.addView(makeText(
                pkg.getName() != null ? pkg.getName() : "Gói luyện thi",
                15, true, R.color.text_primary));

        if (pkg.getDescription() != null && !pkg.getDescription().trim().isEmpty()) {
            TextView desc = makeText(pkg.getDescription().trim(), 12, false, R.color.text_secondary);
            desc.setPadding(0, dp(2), 0, dp(4));
            content.addView(desc);
        }

        StringBuilder meta = new StringBuilder();
        if (pkg.getExamCount() != null && pkg.getExamCount() > 0) {
            meta.append(pkg.getExamCount()).append(" đề thi");
        }
        if (pkg.getDurationDays() != null && pkg.getDurationDays() > 0) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(pkg.getDurationDays()).append(" ngày");
        }
        if (meta.length() > 0) {
            content.addView(makeText(meta.toString(), 12, false, R.color.text_secondary));
        }

        TextView priceView = makeText(Exam.formatVnd(pkg.getPrice()), 16, true, R.color.primary);
        priceView.setPadding(0, dp(6), 0, dp(8));
        content.addView(priceView);

        MaterialButton btnBuy = new MaterialButton(activity);
        btnBuy.setText("Chọn gói này");
        btnBuy.setAllCaps(false);
        btnBuy.setCornerRadius(dp(10));
        btnBuy.setOnClickListener(v -> createOrder(CreatePaymentOrderRequest.forPackage(pkg.getId())));
        content.addView(btnBuy);

        return card;
    }

    private void createOrder(CreatePaymentOrderRequest request) {
        if (!isAlive()) return;
        rootContainer.removeAllViews();
        ProgressBar loading = new ProgressBar(activity);
        rootContainer.addView(loading);
        TextView tvLoading = makeText("Đang tạo mã thanh toán VietQR…", 14, false, R.color.text_secondary);
        tvLoading.setGravity(Gravity.CENTER);
        tvLoading.setPadding(0, dp(8), 0, 0);
        rootContainer.addView(tvLoading);

        commerceApi.createOrder(request).enqueue(new Callback<ApiResponse<PaymentOrderResponse>>() {
            @Override
            public void onResponse(Call<ApiResponse<PaymentOrderResponse>> call,
                                   Response<ApiResponse<PaymentOrderResponse>> response) {
                if (!isAlive()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    activeOrder = response.body().getData();
                    renderPaymentQrStep(activeOrder);
                } else {
                    String err = extractError(response, "Không thể tạo đơn thanh toán");
                    Toast.makeText(activity, err, Toast.LENGTH_LONG).show();
                    renderOptionsStep();
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<PaymentOrderResponse>> call, Throwable t) {
                if (!isAlive()) return;
                Toast.makeText(activity, "Lỗi kết nối khi tạo đơn thanh toán", Toast.LENGTH_LONG).show();
                renderOptionsStep();
            }
        });
    }

    private void renderPaymentQrStep(PaymentOrderResponse order) {
        if (!isAlive() || order == null) return;
        rootContainer.removeAllViews();

        if (order.getItemName() != null && !order.getItemName().trim().isEmpty()) {
            TextView tvItem = makeText(order.getItemName(), 16, true, R.color.text_primary);
            tvItem.setGravity(Gravity.CENTER);
            rootContainer.addView(tvItem);
        }

        TextView tvAmount = makeText(Exam.formatVnd(order.getAmount()), 22, true, R.color.primary);
        tvAmount.setGravity(Gravity.CENTER);
        tvAmount.setPadding(0, dp(4), 0, dp(10));
        rootContainer.addView(tvAmount);

        if (order.getQrImageUrl() != null && !order.getQrImageUrl().trim().isEmpty()) {
            // Keep a white quiet zone around the QR code so banking scanners can decode reliably in dark mode.
            MaterialCardView qrFrame = new MaterialCardView(activity);
            qrFrame.setRadius(dp(12));
            qrFrame.setCardBackgroundColor(ContextCompat.getColor(activity, R.color.white));
            qrFrame.setStrokeWidth(dp(1));
            qrFrame.setStrokeColor(ContextCompat.getColor(activity, R.color.stroke_default));
            LinearLayout.LayoutParams qrFrameLp = new LinearLayout.LayoutParams(dp(230), dp(230));
            qrFrameLp.gravity = Gravity.CENTER_HORIZONTAL;
            qrFrameLp.bottomMargin = dp(12);
            qrFrame.setLayoutParams(qrFrameLp);

            ImageView ivQr = new ImageView(activity);
            ivQr.setPadding(dp(10), dp(10), dp(10), dp(10));
            ivQr.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivQr.setContentDescription("Mã thanh toán VietQR");
            qrFrame.addView(ivQr, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            AvatarLoader.loadMediaImage(activity, ivQr, order.getQrImageUrl());
            rootContainer.addView(qrFrame);
        }

        MaterialCardView infoCard = makeCard();
        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(14), dp(12), dp(14), dp(12));
        infoCard.addView(info);

        if (order.getBankCode() != null) {
            info.addView(makeText("Ngân hàng: " + order.getBankCode(), 13, false, R.color.text_primary));
        }
        if (order.getAccountNumber() != null) {
            info.addView(makeText("Số tài khoản: " + order.getAccountNumber(), 14, true, R.color.text_primary));
        }
        if (order.getAccountName() != null) {
            info.addView(makeText("Chủ tài khoản: " + order.getAccountName(), 13, false, R.color.text_secondary));
        }
        if (order.getTransferContent() != null) {
            TextView tvContent = makeText("Nội dung CK: " + order.getTransferContent(), 14, true, R.color.primary);
            tvContent.setPadding(0, dp(6), 0, 0);
            info.addView(tvContent);
        }
        rootContainer.addView(infoCard);

        if (order.getTransferContent() != null && !order.getTransferContent().trim().isEmpty()) {
            MaterialButton btnCopyContent = new MaterialButton(activity);
            btnCopyContent.setText("Sao chép nội dung chuyển khoản");
            btnCopyContent.setAllCaps(false);
            btnCopyContent.setCornerRadius(dp(10));
            btnCopyContent.setBackgroundColor(ContextCompat.getColor(activity, R.color.surface_subtle));
            btnCopyContent.setTextColor(ContextCompat.getColor(activity, R.color.text_primary));
            btnCopyContent.setOnClickListener(v -> copyToClipboard("Nội dung CK", order.getTransferContent()));
            rootContainer.addView(btnCopyContent);
        }

        MaterialButton btnCheckStatus = new MaterialButton(activity);
        btnCheckStatus.setText("Kiểm tra thanh toán");
        btnCheckStatus.setAllCaps(false);
        btnCheckStatus.setCornerRadius(dp(10));
        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        checkLp.topMargin = dp(8);
        btnCheckStatus.setLayoutParams(checkLp);
        btnCheckStatus.setOnClickListener(v -> pollOrderStatus(btnCheckStatus));
        rootContainer.addView(btnCheckStatus);

        MaterialButton btnCancelOrder = new MaterialButton(activity);
        btnCancelOrder.setText("Hủy đơn thanh toán");
        btnCancelOrder.setAllCaps(false);
        btnCancelOrder.setCornerRadius(dp(10));
        btnCancelOrder.setBackgroundColor(ContextCompat.getColor(activity, R.color.error));
        btnCancelOrder.setTextColor(ContextCompat.getColor(activity, R.color.white));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelLp.topMargin = dp(6);
        btnCancelOrder.setLayoutParams(cancelLp);
        btnCancelOrder.setOnClickListener(v -> cancelActiveOrder(btnCancelOrder, btnCheckStatus));
        rootContainer.addView(btnCancelOrder);
    }

    private void pollOrderStatus(MaterialButton button) {
        if (!isAlive() || activeOrder == null || activeOrder.getOrderCode() == null) return;
        if (button != null) {
            button.setEnabled(false);
            button.setText("Đang kiểm tra…");
        }
        commerceApi.getOrderStatus(activeOrder.getOrderCode()).enqueue(new Callback<ApiResponse<PaymentOrderResponse>>() {
            @Override
            public void onResponse(Call<ApiResponse<PaymentOrderResponse>> call,
                                   Response<ApiResponse<PaymentOrderResponse>> response) {
                if (!isAlive()) return;
                if (button != null) {
                    button.setEnabled(true);
                    button.setText("Kiểm tra thanh toán");
                }
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    PaymentOrderResponse updated = response.body().getData();
                    activeOrder = updated;
                    if (updated.isCompleted()) {
                        Toast.makeText(activity,
                                "Thanh toán thành công! Đề thi đã được mở khóa.", Toast.LENGTH_LONG).show();
                        dialog.dismiss();
                        if (onUnlocked != null) onUnlocked.run();
                    } else if (updated.isPending()) {
                        Toast.makeText(activity,
                                "Chưa nhận được chuyển khoản. Vui lòng thử lại sau ít giây.", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(activity,
                                "Trạng thái đơn: " + updated.getStatus(), Toast.LENGTH_LONG).show();
                        renderOptionsStep();
                    }
                } else {
                    Toast.makeText(activity,
                            extractError(response, "Không kiểm tra được trạng thái đơn"), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<PaymentOrderResponse>> call, Throwable t) {
                if (!isAlive()) return;
                if (button != null) {
                    button.setEnabled(true);
                    button.setText("Kiểm tra thanh toán");
                }
                Toast.makeText(activity, "Lỗi mạng khi kiểm tra thanh toán", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void cancelActiveOrder(MaterialButton button, MaterialButton checkStatusButton) {
        if (!isAlive() || activeOrder == null || activeOrder.getOrderCode() == null) return;
        button.setEnabled(false);
        commerceApi.cancelOrder(activeOrder.getOrderCode()).enqueue(new Callback<ApiResponse<PaymentOrderResponse>>() {
            @Override
            public void onResponse(Call<ApiResponse<PaymentOrderResponse>> call,
                                   Response<ApiResponse<PaymentOrderResponse>> response) {
                if (!isAlive()) return;
                if (isCancelResponseSuccessful(response)) {
                    Toast.makeText(activity, "Đã hủy đơn thanh toán", Toast.LENGTH_SHORT).show();
                    renderOptionsStep();
                } else {
                    button.setEnabled(true);
                    String err = extractError(response, "Không thể hủy đơn thanh toán");
                    Toast.makeText(activity, err, Toast.LENGTH_LONG).show();
                    pollOrderStatus(checkStatusButton);
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<PaymentOrderResponse>> call, Throwable t) {
                if (!isAlive()) return;
                button.setEnabled(true);
                Toast.makeText(activity, "Không thể hủy đơn lúc này", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void copyToClipboard(String label, String value) {
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
            Toast.makeText(activity, "Đã sao chép: " + value, Toast.LENGTH_SHORT).show();
        }
    }

    private MaterialCardView makeCard() {
        MaterialCardView card = new MaterialCardView(activity);
        card.setRadius(dp(12));
        card.setCardElevation(dp(1));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(activity, R.color.stroke_default));
        card.setCardBackgroundColor(ContextCompat.getColor(activity, R.color.card_background));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeText(String text, int sp, boolean bold, int colorRes) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(sp);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(activity, colorRes));
        return tv;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    static boolean isCancelResponseSuccessful(Response<ApiResponse<PaymentOrderResponse>> response) {
        if (response == null || !response.isSuccessful()) {
            return false;
        }
        ApiResponse<PaymentOrderResponse> body = response.body();
        return body == null || body.isSuccess();
    }

    static String extractError(Response<?> response, String fallback) {
        try {
            if (response != null && response.body() instanceof ApiResponse<?>) {
                ApiResponse<?> apiBody = (ApiResponse<?>) response.body();
                if (apiBody.getError() != null && apiBody.getError().getMessage() != null
                        && !apiBody.getError().getMessage().trim().isEmpty()) {
                    return apiBody.getError().getMessage().trim();
                }
                if (apiBody.getMessage() != null && !apiBody.getMessage().trim().isEmpty()) {
                    return apiBody.getMessage().trim();
                }
            }
            ResponseBody body = response != null ? response.errorBody() : null;
            if (body != null) {
                String raw = body.string();
                if (raw != null && !raw.trim().isEmpty()) {
                    JsonElement parsed = JsonParser.parseString(raw);
                    if (parsed.isJsonObject()) {
                        JsonObject json = parsed.getAsJsonObject();
                        JsonElement errEl = json.get("error");
                        if (errEl != null && errEl.isJsonObject()) {
                            JsonElement errMsgEl = errEl.getAsJsonObject().get("message");
                            if (errMsgEl != null && errMsgEl.isJsonPrimitive()) {
                                String msg = errMsgEl.getAsString().trim();
                                if (!msg.isEmpty()) return msg;
                            }
                        }
                        JsonElement msgEl = json.get("message");
                        if (msgEl != null && msgEl.isJsonPrimitive()) {
                            String msg = msgEl.getAsString().trim();
                            if (!msg.isEmpty()) return msg;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return fallback;
    }
}
