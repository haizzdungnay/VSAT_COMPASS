package com.example.v_sat_compass.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.v_sat_compass.MainActivity;
import com.example.v_sat_compass.R;
import com.example.v_sat_compass.databinding.ActivityLoginBinding;
import com.example.v_sat_compass.util.AuthInputValidator;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private AuthViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        viewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        binding.btnLogin.setOnClickListener(v -> doLogin());
        binding.tvGoToRegister.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
        binding.tvForgotPassword.setOnClickListener(v -> showForgotPasswordStep1Dialog());
        binding.btnGoogleLogin.setOnClickListener(v -> handleGoogleSignInClick());

        if (binding.btnBack != null) {
            if (isTaskRoot()) {
                binding.btnBack.setVisibility(View.INVISIBLE);
            } else {
                binding.btnBack.setVisibility(View.VISIBLE);
                binding.btnBack.setOnClickListener(v -> finish());
            }
        }
    }

    private void doLogin() {
        String email = UiUtils.safeText(binding.etEmail);
        String password = UiUtils.safeText(binding.etPassword);

        if (email.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập địa chỉ email", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AuthInputValidator.isValidEmail(email)) {
            Toast.makeText(this, "Địa chỉ email không hợp lệ", Toast.LENGTH_SHORT).show();
            return;
        }
        if (password.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập mật khẩu", Toast.LENGTH_SHORT).show();
            return;
        }

        viewModel.login(email, password).observe(this, resource -> {
            switch (resource.getStatus()) {
                case LOADING:
                    binding.progressBar.setVisibility(View.VISIBLE);
                    binding.btnLogin.setEnabled(false);
                    break;
                case SUCCESS:
                    binding.progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Đăng nhập thành công!", Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(this, MainActivity.class));
                    finishAffinity();
                    break;
                case ERROR:
                    binding.progressBar.setVisibility(View.GONE);
                    binding.btnLogin.setEnabled(true);
                    String msg = UiUtils.nonEmpty(
                            resource.getMessage(),
                            "Đăng nhập thất bại. Vui lòng kiểm tra lại thông tin.");
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    break;
            }
        });
    }

    private void handleGoogleSignInClick() {
        String clientId = getString(R.string.google_web_client_id).trim();
        new AlertDialog.Builder(this)
                .setTitle(R.string.auth_google_not_configured_title)
                .setMessage(clientId.isEmpty()
                        ? R.string.auth_google_not_configured_msg
                        : R.string.auth_google_release_only_msg)
                .setPositiveButton(R.string.btn_close, null)
                .show();
    }

    private void showForgotPasswordStep1Dialog() {
        LinearLayout form = buildDialogContainer();

        TextView desc = new TextView(this);
        desc.setText("Bước 1/2: Nhập email đăng ký để nhận mã đặt lại mật khẩu.");
        desc.setTextSize(13);
        desc.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        desc.setPadding(0, 0, 0, UiUtils.dpToPx(this, 10));
        form.addView(desc);

        String prefillEmail = UiUtils.safeText(binding.etEmail);
        EditText etEmail = UiUtils.createDialogInput(
                this, "Email đăng ký", prefillEmail,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        form.addView(etEmail);

        ProgressBar progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        form.addView(progress);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.auth_forgot_password_title)
                .setView(form)
                .setPositiveButton(R.string.auth_send_reset_code, null)
                .setNeutralButton(R.string.auth_have_token, (d, w) -> showResetPasswordStep2Dialog(
                        UiUtils.safeText(etEmail)))
                .setNegativeButton(R.string.btn_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnSend = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnSend.setOnClickListener(v -> {
                String email = UiUtils.safeText(etEmail);
                if (!AuthInputValidator.isValidEmail(email)) {
                    etEmail.setError("Vui lòng nhập email hợp lệ");
                    return;
                }
                viewModel.forgotPassword(email).observe(this, resource -> {
                    switch (resource.getStatus()) {
                        case LOADING:
                            progress.setVisibility(View.VISIBLE);
                            btnSend.setEnabled(false);
                            break;
                        case SUCCESS:
                            progress.setVisibility(View.GONE);
                            Toast.makeText(this,
                                    UiUtils.nonEmpty(resource.getData(), "Đã gửi mã đặt lại mật khẩu"),
                                    Toast.LENGTH_LONG).show();
                            dialog.dismiss();
                            showResetPasswordStep2Dialog(email);
                            break;
                        case ERROR:
                            progress.setVisibility(View.GONE);
                            btnSend.setEnabled(true);
                            Toast.makeText(this,
                                    UiUtils.nonEmpty(resource.getMessage(), "Không gửi được mã đặt lại"),
                                    Toast.LENGTH_LONG).show();
                            break;
                    }
                });
            });
        });
        dialog.show();
    }

    private void showResetPasswordStep2Dialog(String email) {
        LinearLayout form = buildDialogContainer();

        TextView desc = new TextView(this);
        String target = !UiUtils.isBlank(email) ? (" (" + email + ")") : "";
        desc.setText("Bước 2/2: Nhập mã xác nhận từ email" + target
                + " và mật khẩu mới (tối thiểu 8 ký tự, gồm chữ và số).");
        desc.setTextSize(13);
        desc.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        desc.setPadding(0, 0, 0, UiUtils.dpToPx(this, 10));
        form.addView(desc);

        int passwordType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        EditText etToken = UiUtils.createDialogInput(
                this, "Mã xác nhận (token)", "", InputType.TYPE_CLASS_TEXT);
        EditText etNewPassword = UiUtils.createDialogInput(this, "Mật khẩu mới", "", passwordType);
        EditText etConfirm = UiUtils.createDialogInput(this, "Nhập lại mật khẩu mới", "", passwordType);
        form.addView(etToken);
        form.addView(etNewPassword);
        form.addView(etConfirm);

        ProgressBar progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        form.addView(progress);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.auth_reset_password_title)
                .setView(form)
                .setPositiveButton(R.string.auth_confirm_reset, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnConfirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnConfirm.setOnClickListener(v -> {
                String token = UiUtils.safeText(etToken);
                String newPass = etNewPassword.getText().toString();
                String confirm = etConfirm.getText().toString();
                if (token.isEmpty()) {
                    etToken.setError("Vui lòng nhập mã xác nhận");
                    return;
                }
                if (!AuthInputValidator.isValidPassword(newPass)) {
                    etNewPassword.setError("Mật khẩu tối thiểu 8 ký tự, gồm cả chữ và số");
                    return;
                }
                if (!newPass.equals(confirm)) {
                    etConfirm.setError("Mật khẩu nhập lại không khớp");
                    return;
                }
                viewModel.resetPassword(token, newPass).observe(this, resource -> {
                    switch (resource.getStatus()) {
                        case LOADING:
                            progress.setVisibility(View.VISIBLE);
                            btnConfirm.setEnabled(false);
                            break;
                        case SUCCESS:
                            progress.setVisibility(View.GONE);
                            Toast.makeText(this,
                                    UiUtils.nonEmpty(resource.getData(), "Đặt lại mật khẩu thành công"),
                                    Toast.LENGTH_LONG).show();
                            dialog.dismiss();
                            break;
                        case ERROR:
                            progress.setVisibility(View.GONE);
                            btnConfirm.setEnabled(true);
                            Toast.makeText(this,
                                    UiUtils.nonEmpty(resource.getMessage(), "Đặt lại mật khẩu thất bại"),
                                    Toast.LENGTH_LONG).show();
                            break;
                    }
                });
            });
        });
        dialog.show();
    }

    private LinearLayout buildDialogContainer() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padH = UiUtils.dpToPx(this, 20);
        form.setPadding(padH, UiUtils.dpToPx(this, 12), padH, 0);
        return form;
    }
}
