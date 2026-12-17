package com.example.v_sat_compass.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.v_sat_compass.MainActivity;
import com.example.v_sat_compass.databinding.ActivityRegisterBinding;
import com.example.v_sat_compass.util.AuthInputValidator;
import com.example.v_sat_compass.util.LegalDialogs;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;

public class RegisterActivity extends AppCompatActivity {

    private ActivityRegisterBinding binding;
    private AuthViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        viewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        binding.btnRegister.setOnClickListener(v -> doRegister());
        binding.tvGoToLogin.setOnClickListener(v -> finish());
        binding.tvPrivacyPolicy.setOnClickListener(v -> LegalDialogs.showPrivacyPolicy(this));
        binding.tvTermsOfService.setOnClickListener(v -> LegalDialogs.showTermsOfService(this));
    }

    private void doRegister() {
        String fullName = UiUtils.safeText(binding.etFullName);
        String email = UiUtils.safeText(binding.etEmail);
        String password = binding.etPassword.getText() != null ? binding.etPassword.getText().toString() : "";
        String confirmPassword = binding.etConfirmPassword.getText() != null
                ? binding.etConfirmPassword.getText().toString() : "";

        if (fullName.isEmpty() || email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Vui lòng điền đầy đủ thông tin", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AuthInputValidator.isValidFullName(fullName)) {
            Toast.makeText(this, "Họ và tên phải có ít nhất 2 ký tự", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AuthInputValidator.isValidEmail(email)) {
            Toast.makeText(this, "Địa chỉ email không hợp lệ", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AuthInputValidator.isValidPassword(password)) {
            Toast.makeText(this, "Mật khẩu phải có ít nhất 8 ký tự, bao gồm cả chữ và số",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!password.equals(confirmPassword)) {
            Toast.makeText(this, "Mật khẩu xác nhận không khớp", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!binding.cbAgreeLegal.isChecked()) {
            Toast.makeText(this, "Vui lòng đồng ý với Điều khoản sử dụng và Chính sách bảo mật",
                    Toast.LENGTH_LONG).show();
            return;
        }

        viewModel.register(email, password, fullName).observe(this, resource -> {
            switch (resource.getStatus()) {
                case LOADING:
                    binding.progressBar.setVisibility(View.VISIBLE);
                    binding.btnRegister.setEnabled(false);
                    break;
                case SUCCESS:
                    binding.progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Đăng ký thành công!", Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(this, MainActivity.class));
                    finishAffinity();
                    break;
                case ERROR:
                    binding.progressBar.setVisibility(View.GONE);
                    binding.btnRegister.setEnabled(true);
                    Toast.makeText(this,
                            UiUtils.nonEmpty(resource.getMessage(), "Đăng ký thất bại"),
                            Toast.LENGTH_LONG).show();
                    break;
            }
        });
    }
}
