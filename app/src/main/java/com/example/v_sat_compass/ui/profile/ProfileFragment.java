package com.example.v_sat_compass.ui.profile;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.v_sat_compass.BuildConfig;
import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.AuthApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.GamificationState;
import com.example.v_sat_compass.data.model.UpdateProfileRequest;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.data.repository.AuthRepository;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.data.repository.GamificationRepository;
import com.example.v_sat_compass.databinding.FragmentProfileBinding;
import com.example.v_sat_compass.ui.admin.AdminActivity;
import com.example.v_sat_compass.ui.auth.LoginActivity;
import com.example.v_sat_compass.ui.leaderboard.LeaderboardActivity;
import com.example.v_sat_compass.ui.settings.SettingsActivity;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.AvatarPreferences;
import com.example.v_sat_compass.util.LegalDialogs;
import com.example.v_sat_compass.util.UserRoleHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;

import java.util.HashMap;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private ActivityResultLauncher<Intent> avatarPicker;
    private final AuthRepository authRepository = new AuthRepository();
    private boolean emailVerified = false;
    private boolean hasGoogleLinked = false;
    private String currentEmail = "";
    private TextView tvProfileLevel;
    private TextView tvProfileXp;
    private TextView tvProfileStreak;
    private TextView tvNextLevel;
    private ProgressBar progressLevel;
    private View gamificationCard;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        avatarPicker = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != android.app.Activity.RESULT_OK
                            || result.getData() == null
                            || result.getData().getData() == null) {
                        return;
                    }
                    Uri uri = result.getData().getData();
                    try {
                        requireContext().getContentResolver().takePersistableUriPermission(
                                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (SecurityException ignored) {
                        // Temporary URI providers still work for the current app session.
                    }
                    saveAvatarUri(uri.toString());
                    applyAvatarUri(uri.toString());
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        loadProfile();
        setupGamificationPanel();
        loadGamification();
        loadLocalAvatar();
        setupProfileActions();
        setupAdminAccess();
        setupDevMenu();

        binding.btnLogout.setOnClickListener(v -> {
            authRepository.logout();
            startActivity(new Intent(requireActivity(), LoginActivity.class));
            requireActivity().finishAffinity();
        });

        binding.btnDeleteAccount.setOnClickListener(v -> showDeleteAccountDialog());
    }

    @Override
    public void onResume() {
        super.onResume();
        loadGamification();
    }

    private void setupGamificationPanel() {
        if (binding == null || tvProfileLevel != null) return;
        LinearLayout container = (LinearLayout) binding.getRoot().getChildAt(0);
        LinearLayout contentRoot = (LinearLayout) container.getChildAt(1);

        MaterialCardView card = new MaterialCardView(requireContext());
        card.setRadius(dp(12));
        card.setCardElevation(dp(1));
        card.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.card_background));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(12);
        card.setLayoutParams(cardLp);

        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.addView(content);

        TextView title = profileText("Tiến trình học tập", 16, true, R.color.text_primary);
        content.addView(title);

        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, dp(8));
        content.addView(row);

        tvProfileLevel = profileMetric(row, getString(R.string.home_level_label));
        tvProfileXp = profileMetric(row, getString(R.string.home_xp_label));
        tvProfileStreak = profileMetric(row, getString(R.string.home_streak_label));

        tvNextLevel = profileText("Còn 500 XP để lên cấp tiếp theo", 13, false, R.color.text_secondary);
        content.addView(tvNextLevel);
        progressLevel = new ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
        progressLevel.setMax(500);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
        barLp.topMargin = dp(6);
        progressLevel.setLayoutParams(barLp);
        content.addView(progressLevel);

        gamificationCard = card;
        contentRoot.addView(card, 0);
    }

    private TextView profileMetric(LinearLayout row, String label) {
        LinearLayout col = new LinearLayout(requireContext());
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(android.view.Gravity.CENTER);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = profileText("0", 20, true, R.color.primary);
        TextView caption = profileText(label, 11, false, R.color.text_secondary);
        col.addView(value);
        col.addView(caption);
        row.addView(col);
        return value;
    }

    private TextView profileText(String value, int sp, boolean bold, int color) {
        TextView tv = new TextView(requireContext());
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(ContextCompat.getColor(requireContext(), color));
        if (bold) tv.setTypeface(null, android.graphics.Typeface.BOLD);
        return tv;
    }

    private void loadGamification() {
        if (getContext() == null) return;
        GamificationRepository.getInstance().getState(requireContext(), this::renderGamification);
    }

    private void renderGamification(GamificationState state) {
        if (binding == null || state == null || tvProfileLevel == null) return;
        tvProfileLevel.setText(String.valueOf(state.getLevel()));
        tvProfileXp.setText(String.valueOf(state.getTotalXp()));
        tvProfileStreak.setText(String.valueOf(state.getCurrentStreak()));
        progressLevel.setProgress(state.getXpIntoLevel());
        tvNextLevel.setText("Còn " + state.getXpToNextLevel() + " XP để lên cấp tiếp theo");
    }

    private void loadProfile() {
        String cachedName = UserRoleHelper.getFullName();
        String cachedEmail = UserRoleHelper.getEmail();
        String cachedRole = UserRoleHelper.getRole();

        currentEmail = cachedEmail;
        if (!cachedName.isEmpty()) binding.tvFullName.setText(cachedName);
        if (!cachedEmail.isEmpty()) binding.tvEmail.setText(cachedEmail);
        binding.tvRole.setText(UserRoleHelper.getRoleDisplayName(cachedRole));
        binding.tvRoleBadge.setText(UserRoleHelper.getRoleDisplayName(cachedRole));
        updateEmailVerificationUi(false);

        AuthApi api = ApiClient.getClient().create(AuthApi.class);
        api.getMe().enqueue(new Callback<ApiResponse<UserProfile>>() {
            @Override
            public void onResponse(Call<ApiResponse<UserProfile>> call,
                                   Response<ApiResponse<UserProfile>> response) {
                if (binding == null || !isAdded()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null) {
                    UserProfile user = response.body().getData();

                    currentEmail = user.getEmail() != null ? user.getEmail() : "";
                    binding.tvFullName.setText(user.getFullName() != null ? user.getFullName() : "Chưa cập nhật");
                    binding.tvEmail.setText(user.getEmail() != null ? user.getEmail() : "Chưa cập nhật");
                    binding.tvPhone.setText(user.getPhone() != null && !user.getPhone().isEmpty()
                            ? user.getPhone() : "Chưa cập nhật");
                    binding.tvRole.setText(UserRoleHelper.getRoleDisplayName(user.getRole()));
                    binding.tvRoleBadge.setText(UserRoleHelper.getRoleDisplayName(user.getRole()));
                    hasGoogleLinked = Boolean.TRUE.equals(user.getHasGoogleLinked());
                    updateEmailVerificationUi(user.isEmailVerified());

                    if (user.getAvatarUrl() != null && !user.getAvatarUrl().isEmpty()
                            && getSavedAvatarUri().isEmpty()) {
                        applyAvatarUri(user.getAvatarUrl());
                    }

                    UserRoleHelper.saveUserInfo(user.getId(), user.getFullName(),
                            user.getEmail(), user.getRole());
                    setupAdminAccess();
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<UserProfile>> call, Throwable t) {
                // Keep cached data
            }
        });
    }

    private void updateEmailVerificationUi(boolean verified) {
        emailVerified = verified;
        if (binding == null || getContext() == null) return;
        if (verified) {
            binding.tvEmailVerifiedBadge.setText(R.string.auth_email_verified_badge);
            binding.tvEmailVerifiedBadge.setBackgroundResource(R.drawable.bg_profile_verified_badge);
            binding.tvEmailVerifiedBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_success_text));
            binding.tvVerifyEmailLabel.setText("Email đã được xác thực");
        } else {
            binding.tvEmailVerifiedBadge.setText(R.string.auth_email_unverified_badge);
            binding.tvEmailVerifiedBadge.setBackgroundResource(R.drawable.bg_profile_status_badge);
            binding.tvEmailVerifiedBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_warning_text));
            binding.tvVerifyEmailLabel.setText(R.string.auth_verify_email_title);
        }
    }

    private void setupProfileActions() {
        binding.itemAccountSettings.setOnClickListener(v -> showEditProfileDialog());
        binding.itemChangePassword.setOnClickListener(v -> showChangePasswordDialog());
        binding.itemNotifications.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        binding.itemVerifyEmail.setOnClickListener(v -> {
            if (emailVerified) {
                Snackbar.make(binding.getRoot(), "Email của bạn đã được xác thực.", Snackbar.LENGTH_SHORT).show();
            } else {
                showVerifyEmailDialog();
            }
        });
        binding.itemLeaderboard.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LeaderboardActivity.class)));
        binding.itemPrivacyPolicy.setOnClickListener(v -> LegalDialogs.showPrivacyPolicy(requireContext()));
        binding.itemTermsOfService.setOnClickListener(v -> LegalDialogs.showTermsOfService(requireContext()));
        binding.ivAvatar.setOnClickListener(v -> openAvatarPicker());
    }

    private void showVerifyEmailDialog() {
        if (getContext() == null) return;
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), 0);

        TextView desc = new TextView(requireContext());
        desc.setText("Nhấn \"Gửi mã OTP\" để nhận mã gồm 6 chữ số qua email " + currentEmail
                + ", sau đó nhập mã vào ô bên dưới để xác thực.");
        desc.setTextSize(13);
        desc.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        desc.setPadding(0, 0, 0, dp(10));
        form.addView(desc);

        EditText otpInput = buildInput("Mã OTP 6 chữ số", "", InputType.TYPE_CLASS_NUMBER);
        form.addView(otpInput);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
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
                btnSend.setEnabled(false);
                authRepository.sendVerifyEmail().observe(getViewLifecycleOwner(), resource -> {
                    switch (resource.getStatus()) {
                        case LOADING:
                            break;
                        case SUCCESS:
                            btnSend.setEnabled(true);
                            Toast.makeText(requireContext(),
                                    resource.getData() != null ? resource.getData() : "Đã gửi mã OTP",
                                    Toast.LENGTH_LONG).show();
                            break;
                        case ERROR:
                            btnSend.setEnabled(true);
                            Toast.makeText(requireContext(),
                                    resource.getMessage() != null ? resource.getMessage() : "Không gửi được mã OTP",
                                    Toast.LENGTH_LONG).show();
                            break;
                    }
                });
            });

            btnConfirm.setOnClickListener(v -> {
                String otp = otpInput.getText().toString().trim();
                if (!otp.matches("^[0-9]{6}$")) {
                    otpInput.setError("Mã OTP phải gồm đúng 6 chữ số");
                    return;
                }
                btnConfirm.setEnabled(false);
                authRepository.confirmVerifyEmail(otp).observe(getViewLifecycleOwner(), resource -> {
                    switch (resource.getStatus()) {
                        case LOADING:
                            break;
                        case SUCCESS:
                            updateEmailVerificationUi(true);
                            dialog.dismiss();
                            if (binding != null) {
                                Snackbar.make(binding.getRoot(), "Xác thực email thành công!", Snackbar.LENGTH_SHORT).show();
                            }
                            break;
                        case ERROR:
                            btnConfirm.setEnabled(true);
                            Toast.makeText(requireContext(),
                                    resource.getMessage() != null ? resource.getMessage() : "Mã OTP không hợp lệ",
                                    Toast.LENGTH_LONG).show();
                            break;
                    }
                });
            });
        });
        dialog.show();
    }

    private void showEditProfileDialog() {
        if (getContext() == null || binding == null) return;
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        form.setPadding(pad, dp(8), pad, 0);

        String originalEmail = binding.tvEmail.getText().toString().trim();
        String phoneVal = binding.tvPhone.getText().toString();
        if ("Chưa cập nhật".equals(phoneVal)) phoneVal = "";

        EditText nameInput = buildInput("Họ và tên", binding.tvFullName.getText().toString(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText emailInput = buildInput("Email", originalEmail,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText phoneInput = buildInput("Số điện thoại", phoneVal, InputType.TYPE_CLASS_PHONE);
        EditText currentPasswordInput = buildInput("Mật khẩu hiện tại (khi đổi email)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        form.addView(nameInput);
        form.addView(emailInput);
        form.addView(phoneInput);
        form.addView(currentPasswordInput);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("Cập nhật tài khoản")
                .setView(form)
                .setPositiveButton("Lưu", null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            String email = emailInput.getText().toString().trim();
            String phone = phoneInput.getText().toString().trim();
            String curPassword = currentPasswordInput.getText().toString();

            if (name.length() < 2) {
                nameInput.setError("Nhập họ tên từ 2 ký tự");
                return;
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches() || email.length() > 255) {
                emailInput.setError("Email không hợp lệ");
                return;
            }
            boolean emailChanged = !email.equalsIgnoreCase(originalEmail);
            if (emailChanged && curPassword.isEmpty()) {
                currentPasswordInput.setError("Nhập mật khẩu hiện tại để đổi email");
                return;
            }
            submitProfileUpdate(name, email, phone, emailChanged ? curPassword : null, dialog);
        }));
        dialog.show();
    }

    private void submitProfileUpdate(String name, String email, String phone,
                                     @Nullable String currentPassword, AlertDialog dialog) {
        UpdateProfileRequest req = new UpdateProfileRequest(name, email, phone, currentPassword);
        authRepository.updateProfile(req).observe(getViewLifecycleOwner(), resource -> {
            if (binding == null) return;
            switch (resource.getStatus()) {
                case LOADING:
                    break;
                case SUCCESS:
                    UserProfile user = resource.getData();
                    if (user != null) {
                        currentEmail = user.getEmail() != null ? user.getEmail() : "";
                        binding.tvFullName.setText(user.getFullName());
                        binding.tvEmail.setText(user.getEmail());
                        binding.tvPhone.setText(user.getPhone() != null && !user.getPhone().isEmpty()
                                ? user.getPhone() : "Chưa cập nhật");
                        updateEmailVerificationUi(user.isEmailVerified());
                    }
                    dialog.dismiss();
                    Snackbar.make(binding.getRoot(), "Đã cập nhật hồ sơ", Snackbar.LENGTH_SHORT).show();
                    break;
                case ERROR:
                    Toast.makeText(requireContext(),
                            resource.getMessage() != null ? resource.getMessage() : "Không cập nhật được hồ sơ",
                            Toast.LENGTH_LONG).show();
                    break;
            }
        });
    }

    private void showChangePasswordDialog() {
        if (getContext() == null) return;
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        form.setPadding(pad, dp(8), pad, 0);

        EditText oldInput = buildInput("Mật khẩu cũ", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText newInput = buildInput("Mật khẩu mới", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText confirmInput = buildInput("Nhập lại mật khẩu mới", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(oldInput);
        form.addView(newInput);
        form.addView(confirmInput);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("Đổi mật khẩu")
                .setView(form)
                .setPositiveButton("Lưu", null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String oldPassword = oldInput.getText().toString();
            String newPassword = newInput.getText().toString();
            String confirm = confirmInput.getText().toString();
            if (oldPassword.isEmpty()) {
                oldInput.setError("Vui lòng nhập mật khẩu cũ");
                return;
            }
            if (newPassword.length() < 8 || !newPassword.matches(".*[A-Za-z].*") || !newPassword.matches(".*\\d.*")) {
                newInput.setError("Mật khẩu tối thiểu 8 ký tự, gồm cả chữ và số");
                return;
            }
            if (!newPassword.equals(confirm)) {
                confirmInput.setError("Mật khẩu nhập lại không khớp");
                return;
            }
            submitPasswordChange(oldPassword, newPassword, dialog);
        }));
        dialog.show();
    }

    private void submitPasswordChange(String oldPassword, String newPassword, AlertDialog dialog) {
        Map<String, String> body = new HashMap<>();
        body.put("oldPassword", oldPassword);
        body.put("newPassword", newPassword);
        ApiClient.getClient().create(AuthApi.class).changePassword(body)
                .enqueue(new Callback<ApiResponse<Void>>() {
                    @Override
                    public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                        if (binding == null) return;
                        if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                            dialog.dismiss();
                            Snackbar.make(binding.getRoot(), "Đã đổi mật khẩu thành công", Snackbar.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(requireContext(), "Không đổi được mật khẩu. Kiểm tra lại mật khẩu cũ.", Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                        if (getContext() != null) {
                            Toast.makeText(requireContext(), "Lỗi kết nối khi đổi mật khẩu", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    private void showDeleteAccountDialog() {
        if (getContext() == null) return;
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), 0);

        TextView warning = new TextView(requireContext());
        warning.setText(hasGoogleLinked
                ? getString(R.string.auth_delete_account_warning_google)
                : getString(R.string.auth_delete_account_warning));
        warning.setTextSize(13);
        warning.setTextColor(ContextCompat.getColor(requireContext(), R.color.error));
        warning.setPadding(0, 0, 0, dp(10));
        form.addView(warning);

        String passwordHint = hasGoogleLinked
                ? "Mật khẩu xác nhận (không bắt buộc nếu chỉ dùng Google)"
                : "Mật khẩu xác nhận";
        EditText passwordInput = buildInput(passwordHint, "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(passwordInput);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.auth_delete_account_title)
                .setView(form)
                .setPositiveButton(R.string.auth_delete_account_confirm, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnDelete = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnDelete.setTextColor(ContextCompat.getColor(requireContext(), R.color.error));
            btnDelete.setOnClickListener(v -> {
                String password = passwordInput.getText().toString();
                if (!hasGoogleLinked && password.isEmpty()) {
                    passwordInput.setError("Vui lòng nhập mật khẩu để xác nhận");
                    return;
                }
                btnDelete.setEnabled(false);
                String passwordParam = password.isEmpty() ? null : password;
                authRepository.deleteMyAccount(passwordParam, null).observe(getViewLifecycleOwner(), resource -> {
                    switch (resource.getStatus()) {
                        case LOADING:
                            break;
                        case SUCCESS:
                            dialog.dismiss();
                            Toast.makeText(requireContext(),
                                    resource.getData() != null ? resource.getData() : "Tài khoản đã được xóa",
                                    Toast.LENGTH_LONG).show();
                            startActivity(new Intent(requireActivity(), LoginActivity.class));
                            requireActivity().finishAffinity();
                            break;
                        case ERROR:
                            btnDelete.setEnabled(true);
                            Toast.makeText(requireContext(),
                                    resource.getMessage() != null ? resource.getMessage() : "Không thể xóa tài khoản",
                                    Toast.LENGTH_LONG).show();
                            break;
                    }
                });
            });
        });
        dialog.show();
    }

    private EditText buildInput(String hint, String value, int inputType) {
        EditText input = new EditText(requireContext());
        input.setHint(hint);
        input.setText(value == null ? "" : value);
        input.setSingleLine(true);
        input.setInputType(inputType);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        input.setLayoutParams(lp);
        return input;
    }

    private void openAvatarPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        avatarPicker.launch(intent);
    }

    private void loadLocalAvatar() {
        String avatarUri = getSavedAvatarUri();
        if (!avatarUri.isEmpty()) applyAvatarUri(avatarUri);
    }

    private void applyAvatarUri(String avatarUri) {
        if (binding == null || getContext() == null || avatarUri == null || avatarUri.isEmpty()) return;
        AvatarLoader.load(requireContext(), binding.ivAvatar, avatarUri);
    }

    private void saveAvatarUri(String avatarUri) {
        AvatarPreferences.saveCurrentUserAvatar(requireContext(), avatarUri);
    }

    private String getSavedAvatarUri() {
        return AvatarPreferences.getCurrentUserAvatar(requireContext());
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void setupAdminAccess() {
        if (binding == null) return;

        if (UserRoleHelper.canAccessAdminMode()) {
            binding.cardAdminCenter.setVisibility(View.VISIBLE);
            binding.cardAdminModeToggle.setVisibility(View.VISIBLE);

            binding.cardAdminCenter.setOnClickListener(v -> confirmSwitchToAdminMode());

            binding.switchAdminMode.setOnCheckedChangeListener(null);
            binding.switchAdminMode.setChecked(false);
            binding.switchAdminMode.setOnCheckedChangeListener((btn, checked) -> {
                if (checked) {
                    btn.setChecked(false);
                    confirmSwitchToAdminMode();
                }
            });
        } else {
            binding.cardAdminCenter.setVisibility(View.GONE);
            binding.cardAdminModeToggle.setVisibility(View.GONE);
        }
    }

    private void confirmSwitchToAdminMode() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Chuyển sang Chế độ Quản trị?")
                .setMessage("Bạn sẽ truy cập vào các công cụ quản lý câu hỏi, đề thi và người dùng. "
                        + "Một số tính năng học tập sẽ tạm ẩn.")
                .setPositiveButton("Xác nhận", (dialog, which) -> switchToAdminMode())
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void switchToAdminMode() {
        Intent intent = new Intent(requireContext(), AdminActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
    }

    private void setupDevMenu() {
        if (!BuildConfig.DEBUG) return;
        binding.tvFullName.setOnLongClickListener(v -> {
            showDevMenu();
            return true;
        });
    }

    private void showDevMenu() {
        if (getContext() == null) return;
        new AlertDialog.Builder(requireContext())
                .setTitle("[DEV] Công cụ kiểm thử")
                .setItems(new String[]{
                        "Thêm 50 lịch sử mẫu",
                        "Xóa toàn bộ lịch sử"
                }, (dialog, which) -> {
                    if (which == 0) {
                        injectMockHistory();
                    } else {
                        clearAllHistory();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void injectMockHistory() {
        ExamHistoryRepository.getInstance().injectMockEntries(requireContext(), 50, () -> {
            if (binding == null) return;
            Snackbar.make(binding.getRoot(),
                    "[DEV] Đã thêm 50 bản ghi mẫu vào lịch sử",
                    Snackbar.LENGTH_SHORT).show();
        });
    }

    private void clearAllHistory() {
        ExamHistoryRepository.getInstance().clearAll(requireContext(), () -> {
            if (binding == null) return;
            Snackbar.make(binding.getRoot(),
                    "[DEV] Đã xóa toàn bộ lịch sử",
                    Snackbar.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        tvProfileLevel = null;
        tvProfileXp = null;
        tvProfileStreak = null;
        tvNextLevel = null;
        progressLevel = null;
        gamificationCard = null;
        binding = null;
    }
}
