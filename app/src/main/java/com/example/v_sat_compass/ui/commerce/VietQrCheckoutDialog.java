package com.example.v_sat_compass.ui.commerce;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.commerce.CreatePaymentOrderRequest;
import com.example.v_sat_compass.data.model.commerce.PackageSummaryResponse;
import com.example.v_sat_compass.data.model.commerce.PaymentOrderResponse;
import com.example.v_sat_compass.data.repository.ApiErrorParser;
import com.example.v_sat_compass.data.repository.CommerceRepository;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.button.MaterialButton;

import java.util.List;

import retrofit2.Response;

/**
 * Native VietQR Checkout & Packages dialog for unlocking paid/package exams.
 */
public final class VietQrCheckoutDialog {

    private static final String CANCEL_NETWORK_ERROR = "Không thể hủy đơn lúc này";

    private final AppCompatActivity activity;
    private final CommerceRepository commerceRepository = new CommerceRepository();
    private final long examId;
    private final String examTitle;
    private final String pricingType;
    private final Long examPrice;
    private final Runnable onUnlocked;

    private AlertDialog dialog;
    private LinearLayout rootContainer;
    private PaymentOrderResponse activeOrder;

    private VietQrCheckoutDialog(
            AppCompatActivity activity, long examId, String examTitle,
            String pricingType, Long examPrice, Runnable onUnlocked
    ) {
        this.activity = activity;
        this.examId = examId;
        this.examTitle = examTitle;
        this.pricingType = pricingType;
        this.examPrice = examPrice;
        this.onUnlocked = onUnlocked;
    }

    public static void show(
            @Nullable AppCompatActivity activity, long examId, @Nullable String examTitle,
            @Nullable String pricingType, @Nullable Long examPrice, @Nullable Runnable onUnlocked
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        new VietQrCheckoutDialog(activity, examId, examTitle, pricingType, examPrice, onUnlocked).open();
    }

    private void open() {
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setBackgroundColor(ContextCompat.getColor(activity, R.color.background));
        rootContainer = new LinearLayout(activity);
        rootContainer.setOrientation(LinearLayout.VERTICAL);
        int padH = UiUtils.dpToPx(activity, 18);
        int padV = UiUtils.dpToPx(activity, 14);
        rootContainer.setPadding(padH, padV, padH, padV);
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
        VietQrCheckoutViewBinder.OptionsStepViews views = VietQrCheckoutViewBinder.renderOptionsStep(
                activity, rootContainer, examTitle, pricingType, examPrice,
                () -> createOrder(CreatePaymentOrderRequest.forExam(examId)));

        commerceRepository.getPackages(new CommerceRepository.CommerceCallback<List<PackageSummaryResponse>>() {
            @Override
            public void onSuccess(List<PackageSummaryResponse> packages) {
                if (!isAlive()) return;
                VietQrCheckoutViewBinder.bindPackages(activity, views, packages,
                        packageId -> createOrder(CreatePaymentOrderRequest.forPackage(packageId)));
            }

            @Override
            public void onError(String message) {
                if (isAlive()) VietQrCheckoutViewBinder.bindPackagesError(activity, views, message);
            }
        });
    }

    private void createOrder(@NonNull CreatePaymentOrderRequest request) {
        if (!isAlive()) return;
        VietQrCheckoutViewBinder.renderLoadingStep(
                activity, rootContainer, "Đang tạo mã thanh toán VietQR…");

        commerceRepository.createOrder(request, new CommerceRepository.CommerceCallback<PaymentOrderResponse>() {
            @Override
            public void onSuccess(PaymentOrderResponse order) {
                if (!isAlive()) return;
                activeOrder = order;
                renderPaymentQrStep(order);
            }

            @Override
            public void onError(String message) {
                if (!isAlive()) return;
                toast(UiUtils.nonEmpty(message, "Không thể tạo đơn thanh toán"), Toast.LENGTH_LONG);
                renderOptionsStep();
            }
        });
    }

    private void renderPaymentQrStep(@Nullable PaymentOrderResponse order) {
        if (!isAlive() || order == null) return;
        VietQrCheckoutViewBinder.renderQrTransferStep(
                activity, rootContainer, order,
                new VietQrCheckoutViewBinder.QrStepActions() {
                    @Override
                    public void onCopyTransferContent(@NonNull String transferContent) {
                        copyToClipboard("Nội dung CK", transferContent);
                    }

                    @Override
                    public void onCheckStatus(@NonNull MaterialButton checkStatusButton) {
                        pollOrderStatus(checkStatusButton);
                    }

                    @Override
                    public void onCancelOrder(@NonNull MaterialButton cancelButton,
                                              @NonNull MaterialButton checkStatusButton) {
                        cancelActiveOrder(cancelButton, checkStatusButton);
                    }
                });
    }

    private void pollOrderStatus(@Nullable MaterialButton button) {
        if (!isAlive() || activeOrder == null || activeOrder.getOrderCode() == null) return;
        if (button != null) {
            button.setEnabled(false);
            button.setText("Đang kiểm tra…");
        }
        commerceRepository.getOrderStatus(activeOrder.getOrderCode(),
                new CommerceRepository.CommerceCallback<PaymentOrderResponse>() {
                    @Override
                    public void onSuccess(PaymentOrderResponse updated) {
                        if (!isAlive()) return;
                        restoreCheckButton(button);
                        if (updated == null) return;
                        activeOrder = updated;
                        if (updated.isCompleted()) {
                            toast("Thanh toán thành công! Đề thi đã được mở khóa.", Toast.LENGTH_LONG);
                            dialog.dismiss();
                            if (onUnlocked != null) onUnlocked.run();
                        } else if (updated.isPending()) {
                            toast("Chưa nhận được chuyển khoản. Vui lòng thử lại sau ít giây.",
                                    Toast.LENGTH_SHORT);
                        } else {
                            toast("Trạng thái đơn: " + updated.getStatus(), Toast.LENGTH_LONG);
                            renderOptionsStep();
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAlive()) return;
                        restoreCheckButton(button);
                        toast(UiUtils.nonEmpty(message, "Không kiểm tra được trạng thái đơn"),
                                Toast.LENGTH_SHORT);
                    }
                });
    }

    private void cancelActiveOrder(@NonNull MaterialButton button,
                                   @NonNull MaterialButton checkStatusButton) {
        if (!isAlive() || activeOrder == null || activeOrder.getOrderCode() == null) return;
        button.setEnabled(false);
        commerceRepository.cancelOrder(activeOrder.getOrderCode(),
                new CommerceRepository.CommerceCallback<PaymentOrderResponse>() {
                    @Override
                    public void onSuccess(PaymentOrderResponse data) {
                        if (!isAlive()) return;
                        toast("Đã hủy đơn thanh toán", Toast.LENGTH_SHORT);
                        renderOptionsStep();
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAlive()) return;
                        button.setEnabled(true);
                        String err = UiUtils.nonEmpty(message, "Không thể hủy đơn thanh toán");
                        toast(err, Toast.LENGTH_LONG);
                        if (!CANCEL_NETWORK_ERROR.equals(err)) {
                            pollOrderStatus(checkStatusButton);
                        }
                    }
                });
    }

    private void restoreCheckButton(@Nullable MaterialButton button) {
        if (button != null) {
            button.setEnabled(true);
            button.setText("Kiểm tra thanh toán");
        }
    }

    private void copyToClipboard(String label, String value) {
        ClipboardManager clipboard =
                (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
            toast("Đã sao chép: " + value, Toast.LENGTH_SHORT);
        }
    }

    private void toast(String message, int duration) {
        Toast.makeText(activity, message, duration).show();
    }

    static boolean isCancelResponseSuccessful(Response<ApiResponse<PaymentOrderResponse>> response) {
        return CommerceRepository.isCancelResponseSuccessful(response);
    }

    static String extractError(Response<?> response, String fallback) {
        return ApiErrorParser.extractMessage(response, fallback);
    }
}
