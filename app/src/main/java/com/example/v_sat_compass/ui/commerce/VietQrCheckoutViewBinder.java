package com.example.v_sat_compass.ui.commerce;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.commerce.PackageSummaryResponse;
import com.example.v_sat_compass.data.model.commerce.PaymentOrderResponse;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

/**
 * Programmatic view builder for the VietQR Checkout dialog steps (options, loading, QR transfer).
 */
public final class VietQrCheckoutViewBinder {

    public static final class OptionsStepViews {
        public final ProgressBar progress;
        public final LinearLayout packagesContainer;

        OptionsStepViews(ProgressBar progress, LinearLayout packagesContainer) {
            this.progress = progress;
            this.packagesContainer = packagesContainer;
        }
    }

    public interface PackageSelectListener {
        void onPackageSelected(long packageId);
    }

    public interface QrStepActions {
        void onCopyTransferContent(@NonNull String transferContent);

        void onCheckStatus(@NonNull MaterialButton checkStatusButton);

        void onCancelOrder(
                @NonNull MaterialButton cancelButton,
                @NonNull MaterialButton checkStatusButton
        );
    }

    private VietQrCheckoutViewBinder() {}

    @NonNull
    public static OptionsStepViews renderOptionsStep(
            @NonNull Context context,
            @NonNull LinearLayout rootContainer,
            @Nullable String examTitle,
            @Nullable String pricingType,
            @Nullable Long examPrice,
            @NonNull Runnable onBuySingleExam
    ) {
        rootContainer.removeAllViews();

        TextView tvSubtitle = makeText(
                context,
                !UiUtils.isBlank(examTitle)
                        ? "Chọn cách mở khóa cho \"" + examTitle.trim() + "\":"
                        : "Chọn hình thức thanh toán VietQR để mở khóa đề thi:",
                14,
                false,
                R.color.text_secondary
        );
        tvSubtitle.setPadding(0, 0, 0, UiUtils.dpToPx(context, 12));
        rootContainer.addView(tvSubtitle);

        boolean allowSingleExam = !"PACKAGE".equalsIgnoreCase(pricingType)
                && examPrice != null && examPrice > 0L;
        if (allowSingleExam) {
            MaterialCardView singleCard = makeCard(context);
            LinearLayout content = buildCardContent(context);
            singleCard.addView(content);

            content.addView(makeText(context, "Mua lẻ đề thi này", 15, true, R.color.text_primary));
            TextView tvPrice = makeText(context, Exam.formatVnd(examPrice), 18, true, R.color.primary);
            tvPrice.setPadding(0, UiUtils.dpToPx(context, 4), 0, UiUtils.dpToPx(context, 8));
            content.addView(tvPrice);

            MaterialButton btnBuySingle = buildActionButton(
                    context, "Thanh toán VietQR • " + Exam.formatVnd(examPrice));
            btnBuySingle.setOnClickListener(v -> onBuySingleExam.run());
            content.addView(btnBuySingle);
            rootContainer.addView(singleCard);
        }

        TextView tvPackagesHeader = makeText(
                context, "Các gói luyện thi ưu đãi", 15, true, R.color.text_primary);
        tvPackagesHeader.setPadding(0, UiUtils.dpToPx(context, 8), 0, UiUtils.dpToPx(context, 8));
        rootContainer.addView(tvPackagesHeader);

        ProgressBar progress = new ProgressBar(context);
        rootContainer.addView(progress);

        LinearLayout packagesContainer = new LinearLayout(context);
        packagesContainer.setOrientation(LinearLayout.VERTICAL);
        rootContainer.addView(packagesContainer);

        return new OptionsStepViews(progress, packagesContainer);
    }

    public static void bindPackages(
            @NonNull Context context,
            @NonNull OptionsStepViews views,
            @Nullable List<PackageSummaryResponse> packages,
            @NonNull PackageSelectListener listener
    ) {
        views.progress.setVisibility(View.GONE);
        views.packagesContainer.removeAllViews();
        if (packages == null || packages.isEmpty()) {
            views.packagesContainer.addView(makeText(
                    context,
                    "Hiện chưa có gói luyện thi nào khả dụng.",
                    13,
                    false,
                    R.color.text_secondary
            ));
            return;
        }
        int added = 0;
        for (PackageSummaryResponse pkg : packages) {
            if (pkg != null && pkg.getId() != null) {
                views.packagesContainer.addView(buildPackageCard(context, pkg, listener));
                added++;
            }
        }
        if (added == 0) {
            views.packagesContainer.addView(makeText(
                    context,
                    "Hiện chưa có gói luyện thi nào khả dụng.",
                    13,
                    false,
                    R.color.text_secondary
            ));
        }
    }

    public static void bindPackagesError(
            @NonNull Context context,
            @NonNull OptionsStepViews views,
            @Nullable String message
    ) {
        views.progress.setVisibility(View.GONE);
        views.packagesContainer.removeAllViews();
        views.packagesContainer.addView(makeText(
                context,
                UiUtils.nonEmpty(message, "Không tải được danh sách gói luyện thi."),
                13,
                false,
                R.color.error
        ));
    }

    public static void renderLoadingStep(
            @NonNull Context context,
            @NonNull LinearLayout rootContainer,
            @NonNull String message
    ) {
        rootContainer.removeAllViews();
        rootContainer.addView(new ProgressBar(context));
        TextView tvLoading = makeText(context, message, 14, false, R.color.text_secondary);
        tvLoading.setGravity(Gravity.CENTER);
        tvLoading.setPadding(0, UiUtils.dpToPx(context, 8), 0, 0);
        rootContainer.addView(tvLoading);
    }

    public static void renderQrTransferStep(
            @NonNull Context context,
            @NonNull LinearLayout rootContainer,
            @NonNull PaymentOrderResponse order,
            @NonNull QrStepActions actions
    ) {
        rootContainer.removeAllViews();

        if (!UiUtils.isBlank(order.getItemName())) {
            TextView tvItem = makeText(context, order.getItemName(), 16, true, R.color.text_primary);
            tvItem.setGravity(Gravity.CENTER);
            rootContainer.addView(tvItem);
        }

        TextView tvAmount = makeText(context, Exam.formatVnd(order.getAmount()), 22, true, R.color.primary);
        tvAmount.setGravity(Gravity.CENTER);
        tvAmount.setPadding(0, UiUtils.dpToPx(context, 4), 0, UiUtils.dpToPx(context, 10));
        rootContainer.addView(tvAmount);

        if (!UiUtils.isBlank(order.getQrImageUrl())) {
            rootContainer.addView(buildQrImageFrame(context, order.getQrImageUrl()));
        }

        rootContainer.addView(buildTransferInfoCard(context, order));

        if (!UiUtils.isBlank(order.getTransferContent())) {
            MaterialButton btnCopyContent = buildActionButton(
                    context, "Sao chép nội dung chuyển khoản");
            btnCopyContent.setBackgroundColor(ContextCompat.getColor(context, R.color.surface_subtle));
            btnCopyContent.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
            btnCopyContent.setOnClickListener(v ->
                    actions.onCopyTransferContent(order.getTransferContent()));
            rootContainer.addView(btnCopyContent);
        }

        MaterialButton btnCheckStatus = buildActionButton(context, "Kiểm tra thanh toán");
        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        checkLp.topMargin = UiUtils.dpToPx(context, 8);
        btnCheckStatus.setLayoutParams(checkLp);
        btnCheckStatus.setOnClickListener(v -> actions.onCheckStatus(btnCheckStatus));
        rootContainer.addView(btnCheckStatus);

        MaterialButton btnCancelOrder = buildActionButton(context, "Hủy đơn thanh toán");
        btnCancelOrder.setBackgroundColor(ContextCompat.getColor(context, R.color.error));
        btnCancelOrder.setTextColor(ContextCompat.getColor(context, R.color.white));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelLp.topMargin = UiUtils.dpToPx(context, 6);
        btnCancelOrder.setLayoutParams(cancelLp);
        btnCancelOrder.setOnClickListener(v -> actions.onCancelOrder(btnCancelOrder, btnCheckStatus));
        rootContainer.addView(btnCancelOrder);
    }

    private static MaterialCardView buildPackageCard(
            @NonNull Context context,
            @NonNull PackageSummaryResponse pkg,
            @NonNull PackageSelectListener listener
    ) {
        MaterialCardView card = makeCard(context);
        LinearLayout content = buildCardContent(context);
        card.addView(content);

        content.addView(makeText(
                context,
                UiUtils.nonEmpty(pkg.getName(), "Gói luyện thi"),
                15,
                true,
                R.color.text_primary
        ));

        if (!UiUtils.isBlank(pkg.getDescription())) {
            TextView desc = makeText(
                    context, pkg.getDescription().trim(), 12, false, R.color.text_secondary);
            desc.setPadding(0, UiUtils.dpToPx(context, 2), 0, UiUtils.dpToPx(context, 4));
            content.addView(desc);
        }

        StringBuilder meta = new StringBuilder();
        if (pkg.getExamCount() != null && pkg.getExamCount() > 0) {
            meta.append(pkg.getExamCount()).append(" đề thi");
        }
        if (pkg.getDurationDays() != null && pkg.getDurationDays() > 0) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            meta.append(pkg.getDurationDays()).append(" ngày");
        }
        if (meta.length() > 0) {
            content.addView(makeText(context, meta.toString(), 12, false, R.color.text_secondary));
        }

        TextView priceView = makeText(context, Exam.formatVnd(pkg.getPrice()), 16, true, R.color.primary);
        priceView.setPadding(0, UiUtils.dpToPx(context, 6), 0, UiUtils.dpToPx(context, 8));
        content.addView(priceView);

        MaterialButton btnBuy = buildActionButton(context, "Chọn gói này");
        btnBuy.setOnClickListener(v -> listener.onPackageSelected(pkg.getId()));
        content.addView(btnBuy);
        return card;
    }

    private static MaterialCardView buildQrImageFrame(
            @NonNull Context context,
            @NonNull String qrImageUrl
    ) {
        // Keep a white quiet zone around the QR code so banking scanners decode reliably in dark mode.
        MaterialCardView qrFrame = new MaterialCardView(context);
        qrFrame.setRadius(UiUtils.dpToPx(context, 12));
        qrFrame.setCardBackgroundColor(ContextCompat.getColor(context, R.color.white));
        qrFrame.setStrokeWidth(UiUtils.dpToPx(context, 1));
        qrFrame.setStrokeColor(ContextCompat.getColor(context, R.color.stroke_default));
        int size = UiUtils.dpToPx(context, 230);
        LinearLayout.LayoutParams qrFrameLp = new LinearLayout.LayoutParams(size, size);
        qrFrameLp.gravity = Gravity.CENTER_HORIZONTAL;
        qrFrameLp.bottomMargin = UiUtils.dpToPx(context, 12);
        qrFrame.setLayoutParams(qrFrameLp);

        ImageView ivQr = new ImageView(context);
        int pad = UiUtils.dpToPx(context, 10);
        ivQr.setPadding(pad, pad, pad, pad);
        ivQr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ivQr.setContentDescription("Mã thanh toán VietQR");
        qrFrame.addView(ivQr, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        AvatarLoader.loadMediaImage(context, ivQr, qrImageUrl);
        return qrFrame;
    }

    private static MaterialCardView buildTransferInfoCard(
            @NonNull Context context,
            @NonNull PaymentOrderResponse order
    ) {
        MaterialCardView infoCard = makeCard(context);
        LinearLayout info = buildCardContent(context);
        infoCard.addView(info);

        if (order.getBankCode() != null) {
            info.addView(makeText(
                    context, "Ngân hàng: " + order.getBankCode(), 13, false, R.color.text_primary));
        }
        if (order.getAccountNumber() != null) {
            info.addView(makeText(
                    context, "Số tài khoản: " + order.getAccountNumber(), 14, true, R.color.text_primary));
        }
        if (order.getAccountName() != null) {
            info.addView(makeText(
                    context, "Chủ tài khoản: " + order.getAccountName(), 13, false, R.color.text_secondary));
        }
        if (order.getTransferContent() != null) {
            TextView tvContent = makeText(
                    context, "Nội dung CK: " + order.getTransferContent(), 14, true, R.color.primary);
            tvContent.setPadding(0, UiUtils.dpToPx(context, 6), 0, 0);
            info.addView(tvContent);
        }
        return infoCard;
    }

    private static MaterialCardView makeCard(@NonNull Context context) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(UiUtils.dpToPx(context, 12));
        card.setCardElevation(UiUtils.dpToPx(context, 1));
        card.setStrokeWidth(UiUtils.dpToPx(context, 1));
        card.setStrokeColor(ContextCompat.getColor(context, R.color.stroke_default));
        card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_background));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiUtils.dpToPx(context, 10);
        card.setLayoutParams(lp);
        return card;
    }

    private static LinearLayout buildCardContent(@NonNull Context context) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int padH = UiUtils.dpToPx(context, 14);
        int padV = UiUtils.dpToPx(context, 12);
        content.setPadding(padH, padV, padH, padV);
        return content;
    }

    private static MaterialButton buildActionButton(@NonNull Context context, @NonNull String text) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setCornerRadius(UiUtils.dpToPx(context, 10));
        return btn;
    }

    private static TextView makeText(
            @NonNull Context context,
            @NonNull String text,
            int sp,
            boolean bold,
            @ColorRes int colorRes
    ) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(sp);
        if (bold) {
            tv.setTypeface(null, Typeface.BOLD);
        }
        tv.setTextColor(ContextCompat.getColor(context, colorRes));
        return tv;
    }
}
