package com.example.v_sat_compass.ui.profile;

import android.content.Context;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.UpdateProfileRequest;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.data.repository.AuthRepository;
import com.example.v_sat_compass.util.AuthInputValidator;
import com.example.v_sat_compass.util.UiUtils;

/**
 * Dialog builders for Profile account management (Verify Email OTP, Edit Profile,
 * Change Password, and Delete Account) delegating to {@link AuthRepository} and
 * {@link AuthInputValidator}.
 */
public final class ProfileAccountDialogs {

    public interface ProfileUpdateListener {
        void onUpdated(@Nullable UserProfile user);
    }

    public interface AccountDeletedListener {
        void onDeleted(@Nullable String message);
    }

    private ProfileAccountDialogs() {}

    public static void showVerifyEmailDialog(
            @NonNull Fragment fragment,
            @NonNull AuthRepository authRepository,
            @NonNull String currentEmail,
            @NonNull Runnable onVerified
    ) {
        Context context = fragment.getContext();
        if (context == null || !fragment.isAdded()) {
            return;
        }
        LinearLayout form = buildDialogForm(context, 12);

        TextView desc = new TextView(context);
        desc.setText("Nhấn \"Gửi mã OTP\" để nhận mã gồm 6 chữ số qua email " + currentEmail
                + ", sau đó nhập mã vào ô bên dưới để xác thực.");
        desc.setTextSize(13);
        desc.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        desc.setPadding(0, 0, 0, UiUtils.dpToPx(context, 10));
        form.addView(desc);

        EditText otpInput = UiUtils.createDialogInput(
                context, "Mã OTP 6 chữ số", "", InputType.TYPE_CLASS_NUMBER);
        form.addView(otpInput);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.auth_verify_email_title)
                .setView(form)
                .setPositiveButton(R.string.auth_verify_email_confirm, null)
                .setNeutralButton(R.string.auth_verify_email_send, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnSend = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            Button btnConfirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE);

            btnSend.setOnClickListener(v -> {
                if (!fragment.isAdded()) {
                    return;
                }
                btnSend.setEnabled(false);
                authRepository.sendVerifyEmail().observe(fragment.getViewLifecycleOwner(), resource -> {
                    if (!fragment.isAdded() || resource == null) {
                        return;
                    }
                    switch (resource.getStatus()) {
                        case LOADING:
                            break;
                        case SUCCESS:
                            btnSend.setEnabled(true);
                            Toast.makeText(
                                    fragment.requireContext(),
                                    UiUtils.nonEmpty(resource.getData(), "Đã gửi mã OTP"),
                                    Toast.LENGTH_LONG
                            ).show();
                            break;
                        case ERROR:
                            btnSend.setEnabled(true);
                            Toast.makeText(
                                    fragment.requireContext(),
                                    UiUtils.nonEmpty(resource.getMessage(), "Không gửi được mã OTP"),
                                    Toast.LENGTH_LONG
                            ).show();
                            break;
                    }
                });
            });

            btnConfirm.setOnClickListener(v -> {
                if (!fragment.isAdded()) {
                    return;
                }
                String otp = UiUtils.safeText(otpInput);
                if (!AuthInputValidator.isValidOtpCode(otp)) {
                    otpInput.setError("Mã OTP phải gồm đúng 6 chữ số");
                    return;
                }
                btnConfirm.setEnabled(false);
                authRepository.confirmVerifyEmail(otp)
                        .observe(fragment.getViewLifecycleOwner(), resource -> {
                            if (!fragment.isAdded() || resource == null) {
                                return;
                            }
                            switch (resource.getStatus()) {
                                case LOADING:
                                    break;
                                case SUCCESS:
                                    dialog.dismiss();
                                    onVerified.run();
                                    break;
                                case ERROR:
                                    btnConfirm.setEnabled(true);
                                    Toast.makeText(
                                            fragment.requireContext(),
                                            UiUtils.nonEmpty(
                                                    resource.getMessage(), "Mã OTP không hợp lệ"),
                                            Toast.LENGTH_LONG
                                    ).show();
                                    break;
                            }
                        });
            });
        });
        dialog.show();
    }

    public static void showEditProfileDialog(
            @NonNull Fragment fragment,
            @NonNull AuthRepository authRepository,
            @NonNull String currentName,
            @NonNull String originalEmail,
            @NonNull String currentPhone,
            @NonNull ProfileUpdateListener listener
    ) {
        Context context = fragment.getContext();
        if (context == null || !fragment.isAdded()) {
            return;
        }
        LinearLayout form = buildDialogForm(context, 8);
        String phoneVal = "Chưa cập nhật".equals(currentPhone) ? "" : currentPhone;

        EditText nameInput = UiUtils.createDialogInput(
                context, "Họ và tên", currentName,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText emailInput = UiUtils.createDialogInput(
                context, "Email", originalEmail,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText phoneInput = UiUtils.createDialogInput(
                context, "Số điện thoại", phoneVal, InputType.TYPE_CLASS_PHONE);
        EditText currentPasswordInput = UiUtils.createDialogInput(
                context, "Mật khẩu hiện tại (khi đổi email)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        form.addView(nameInput);
        form.addView(emailInput);
        form.addView(phoneInput);
        form.addView(currentPasswordInput);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Cập nhật tài khoản")
                .setView(form)
                .setPositiveButton("Lưu", null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!fragment.isAdded()) {
                return;
            }
            String name = UiUtils.safeText(nameInput);
            String email = UiUtils.safeText(emailInput);
            String phone = UiUtils.safeText(phoneInput);
            String curPassword = currentPasswordInput.getText().toString();

            if (!AuthInputValidator.isValidFullName(name)) {
                nameInput.setError("Nhập họ tên từ 2 ký tự");
                return;
            }
            if (!AuthInputValidator.isValidEmail(email)) {
                emailInput.setError("Email không hợp lệ");
                return;
            }
            boolean emailChanged = !email.equalsIgnoreCase(originalEmail);
            if (emailChanged && curPassword.isEmpty()) {
                currentPasswordInput.setError("Nhập mật khẩu hiện tại để đổi email");
                return;
            }
            UpdateProfileRequest req = new UpdateProfileRequest(
                    name, email, phone, emailChanged ? curPassword : null);
            authRepository.updateProfile(req).observe(fragment.getViewLifecycleOwner(), resource -> {
                if (!fragment.isAdded() || resource == null) {
                    return;
                }
                switch (resource.getStatus()) {
                    case LOADING:
                        break;
                    case SUCCESS:
                        dialog.dismiss();
                        listener.onUpdated(resource.getData());
                        break;
                    case ERROR:
                        Toast.makeText(
                                fragment.requireContext(),
                                UiUtils.nonEmpty(resource.getMessage(), "Không cập nhật được hồ sơ"),
                                Toast.LENGTH_LONG
                        ).show();
                        break;
                }
            });
        }));
        dialog.show();
    }

    public static void showChangePasswordDialog(
            @NonNull Fragment fragment,
            @NonNull AuthRepository authRepository,
            @NonNull Runnable onChanged
    ) {
        Context context = fragment.getContext();
        if (context == null || !fragment.isAdded()) {
            return;
        }
        LinearLayout form = buildDialogForm(context, 8);
        int passwordType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;

        EditText oldInput = UiUtils.createDialogInput(context, "Mật khẩu cũ", "", passwordType);
        EditText newInput = UiUtils.createDialogInput(context, "Mật khẩu mới", "", passwordType);
        EditText confirmInput = UiUtils.createDialogInput(
                context, "Nhập lại mật khẩu mới", "", passwordType);
        form.addView(oldInput);
        form.addView(newInput);
        form.addView(confirmInput);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Đổi mật khẩu")
                .setView(form)
                .setPositiveButton("Lưu", null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnSave = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnSave.setOnClickListener(v -> {
                if (!fragment.isAdded()) {
                    return;
                }
                String oldPassword = oldInput.getText().toString();
                String newPassword = newInput.getText().toString();
                String confirm = confirmInput.getText().toString();
                if (oldPassword.isEmpty()) {
                    oldInput.setError("Vui lòng nhập mật khẩu cũ");
                    return;
                }
                if (!AuthInputValidator.isValidPassword(newPassword)) {
                    newInput.setError("Mật khẩu tối thiểu 8 ký tự, gồm cả chữ và số");
                    return;
                }
                if (!newPassword.equals(confirm)) {
                    confirmInput.setError("Mật khẩu nhập lại không khớp");
                    return;
                }
                btnSave.setEnabled(false);
                authRepository.changePassword(oldPassword, newPassword, new AuthRepository.AuthCallback<Void>() {
                    @Override
                    public void onSuccess(Void data) {
                        if (!fragment.isAdded()) {
                            return;
                        }
                        dialog.dismiss();
                        onChanged.run();
                    }

                    @Override
                    public void onError(String message) {
                        if (!fragment.isAdded()) {
                            return;
                        }
                        btnSave.setEnabled(true);
                        Toast.makeText(
                                fragment.requireContext(),
                                UiUtils.nonEmpty(message,
                                        "Không đổi được mật khẩu. Kiểm tra lại mật khẩu cũ."),
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                });
            });
        });
        dialog.show();
    }

    public static void showDeleteAccountDialog(
            @NonNull Fragment fragment,
            @NonNull AuthRepository authRepository,
            boolean hasGoogleLinked,
            @NonNull AccountDeletedListener listener
    ) {
        Context context = fragment.getContext();
        if (context == null || !fragment.isAdded()) {
            return;
        }
        LinearLayout form = buildDialogForm(context, 12);

        TextView warning = new TextView(context);
        warning.setText(hasGoogleLinked
                ? context.getString(R.string.auth_delete_account_warning_google)
                : context.getString(R.string.auth_delete_account_warning));
        warning.setTextSize(13);
        warning.setTextColor(ContextCompat.getColor(context, R.color.error));
        warning.setPadding(0, 0, 0, UiUtils.dpToPx(context, 10));
        form.addView(warning);

        String passwordHint = hasGoogleLinked
                ? "Mật khẩu xác nhận (không bắt buộc nếu chỉ dùng Google)"
                : "Mật khẩu xác nhận";
        EditText passwordInput = UiUtils.createDialogInput(
                context, passwordHint, "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(passwordInput);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.auth_delete_account_title)
                .setView(form)
                .setPositiveButton(R.string.auth_delete_account_confirm, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnDelete = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnDelete.setTextColor(ContextCompat.getColor(context, R.color.error));
            btnDelete.setOnClickListener(v -> {
                if (!fragment.isAdded()) {
                    return;
                }
                String password = passwordInput.getText().toString();
                if (!hasGoogleLinked && password.isEmpty()) {
                    passwordInput.setError("Vui lòng nhập mật khẩu để xác nhận");
                    return;
                }
                btnDelete.setEnabled(false);
                String passwordParam = password.isEmpty() ? null : password;
                authRepository.deleteMyAccount(passwordParam, null)
                        .observe(fragment.getViewLifecycleOwner(), resource -> {
                            if (!fragment.isAdded() || resource == null) {
                                return;
                            }
                            switch (resource.getStatus()) {
                                case LOADING:
                                    break;
                                case SUCCESS:
                                    dialog.dismiss();
                                    listener.onDeleted(resource.getData());
                                    break;
                                case ERROR:
                                    btnDelete.setEnabled(true);
                                    Toast.makeText(
                                            fragment.requireContext(),
                                            UiUtils.nonEmpty(
                                                    resource.getMessage(), "Không thể xóa tài khoản"),
                                            Toast.LENGTH_LONG
                                    ).show();
                                    break;
                            }
                        });
            });
        });
        dialog.show();
    }

    private static LinearLayout buildDialogForm(@NonNull Context context, int topPadDp) {
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int padH = UiUtils.dpToPx(context, 20);
        form.setPadding(padH, UiUtils.dpToPx(context, topPadDp), padH, 0);
        return form;
    }
}
