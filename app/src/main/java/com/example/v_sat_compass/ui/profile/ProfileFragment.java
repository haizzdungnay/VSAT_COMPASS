package com.example.v_sat_compass.ui.profile;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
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
import com.example.v_sat_compass.data.model.GamificationState;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.data.repository.AuthRepository;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.data.repository.GamificationRepository;
import com.example.v_sat_compass.databinding.FragmentProfileBinding;
import com.example.v_sat_compass.ui.admin.AdminActivity;
import com.example.v_sat_compass.ui.auth.LoginActivity;
import com.example.v_sat_compass.ui.common.GamificationCardBinder;
import com.example.v_sat_compass.ui.leaderboard.LeaderboardActivity;
import com.example.v_sat_compass.ui.settings.SettingsActivity;
import com.example.v_sat_compass.util.AvatarLoader;
import com.example.v_sat_compass.util.AvatarPreferences;
import com.example.v_sat_compass.util.LegalDialogs;
import com.example.v_sat_compass.util.UiUtils;
import com.example.v_sat_compass.util.UserRoleHelper;
import com.google.android.material.snackbar.Snackbar;

public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private ActivityResultLauncher<Intent> avatarPicker;
    private final AuthRepository authRepository = new AuthRepository();
    private GamificationCardBinder gamificationCardBinder;
    private boolean emailVerified = false;
    private boolean hasGoogleLinked = false;
    private String currentEmail = "";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        avatarPicker = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (!isAdded() || getContext() == null
                            || result.getResultCode() != Activity.RESULT_OK
                            || result.getData() == null || result.getData().getData() == null) {
                        return;
                    }
                    Uri uri = result.getData().getData();
                    try {
                        requireContext().getContentResolver().takePersistableUriPermission(
                                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (SecurityException ignored) {
                        // Temporary URI providers still work for the current app session.
                    }
                    AvatarPreferences.saveCurrentUserAvatar(requireContext(), uri.toString());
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
        LinearLayout container = (LinearLayout) binding.getRoot().getChildAt(0);
        LinearLayout contentRoot = (LinearLayout) container.getChildAt(1);
        gamificationCardBinder = GamificationCardBinder.attachProfileCard(requireContext(), contentRoot, 0);
        loadLocalAvatar();
        setupProfileActions();
        setupAdminAccess();
        setupDevMenu();

        binding.btnLogout.setOnClickListener(v -> {
            if (!isAdded()) return;
            authRepository.logout();
            navigateToLogin();
        });
        binding.btnDeleteAccount.setOnClickListener(v ->
                ProfileAccountDialogs.showDeleteAccountDialog(this, authRepository, hasGoogleLinked, message -> {
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(), UiUtils.nonEmpty(message, "Tài khoản đã được xóa"),
                            Toast.LENGTH_LONG).show();
                    navigateToLogin();
                }));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getContext() != null) {
            GamificationRepository.getInstance().getState(requireContext(), this::renderGamification);
        }
    }

    private void renderGamification(@Nullable GamificationState state) {
        if (binding == null || !isAdded() || gamificationCardBinder == null || state == null) return;
        gamificationCardBinder.bind(requireContext(), state);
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

        authRepository.getMe(new AuthRepository.AuthCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile user) {
                if (binding == null || !isAdded() || user == null) return;
                bindProfileData(user);
                if (!UiUtils.isBlank(user.getAvatarUrl()) && getSavedAvatarUri().isEmpty()) {
                    applyAvatarUri(user.getAvatarUrl());
                }
                UserRoleHelper.saveUserInfo(
                        user.getId(), user.getFullName(), user.getEmail(), user.getRole());
                setupAdminAccess();
            }

            @Override
            public void onError(String message) {
                // Keep cached profile data when offline or request fails.
            }
        });
    }

    private void bindProfileData(@NonNull UserProfile user) {
        currentEmail = UiUtils.nonEmpty(user.getEmail());
        binding.tvFullName.setText(UiUtils.nonEmpty(user.getFullName(), "Chưa cập nhật"));
        binding.tvEmail.setText(UiUtils.nonEmpty(user.getEmail(), "Chưa cập nhật"));
        binding.tvPhone.setText(UiUtils.nonEmpty(user.getPhone(), "Chưa cập nhật"));
        binding.tvRole.setText(UserRoleHelper.getRoleDisplayName(user.getRole()));
        binding.tvRoleBadge.setText(UserRoleHelper.getRoleDisplayName(user.getRole()));
        hasGoogleLinked = Boolean.TRUE.equals(user.getHasGoogleLinked());
        updateEmailVerificationUi(user.isEmailVerified());
    }

    private void updateEmailVerificationUi(boolean verified) {
        emailVerified = verified;
        if (binding == null || !isAdded() || getContext() == null) return;
        binding.tvEmailVerifiedBadge.setText(verified
                ? R.string.auth_email_verified_badge : R.string.auth_email_unverified_badge);
        binding.tvEmailVerifiedBadge.setBackgroundResource(verified
                ? R.drawable.bg_profile_verified_badge : R.drawable.bg_profile_status_badge);
        binding.tvEmailVerifiedBadge.setTextColor(ContextCompat.getColor(requireContext(),
                verified ? R.color.badge_success_text : R.color.badge_warning_text));
        binding.tvVerifyEmailLabel.setText(verified
                ? "Email đã được xác thực" : getString(R.string.auth_verify_email_title));
    }

    private void setupProfileActions() {
        binding.itemAccountSettings.setOnClickListener(v -> {
            if (binding == null || !isAdded()) return;
            ProfileAccountDialogs.showEditProfileDialog(
                    this, authRepository,
                    UiUtils.safeText(binding.tvFullName),
                    UiUtils.safeText(binding.tvEmail),
                    UiUtils.safeText(binding.tvPhone),
                    user -> {
                        if (binding == null || !isAdded()) return;
                        if (user != null) bindProfileData(user);
                        showSnackbar("Đã cập nhật hồ sơ");
                    });
        });
        binding.itemChangePassword.setOnClickListener(v ->
                ProfileAccountDialogs.showChangePasswordDialog(
                        this, authRepository, () -> showSnackbar("Đã đổi mật khẩu thành công")));
        binding.itemNotifications.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        binding.itemVerifyEmail.setOnClickListener(v -> {
            if (emailVerified) {
                showSnackbar("Email của bạn đã được xác thực.");
            } else {
                ProfileAccountDialogs.showVerifyEmailDialog(this, authRepository, currentEmail, () -> {
                    if (binding == null || !isAdded()) return;
                    updateEmailVerificationUi(true);
                    showSnackbar("Xác thực email thành công!");
                });
            }
        });
        binding.itemLeaderboard.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LeaderboardActivity.class)));
        binding.itemPrivacyPolicy.setOnClickListener(v -> LegalDialogs.showPrivacyPolicy(requireContext()));
        binding.itemTermsOfService.setOnClickListener(v -> LegalDialogs.showTermsOfService(requireContext()));
        binding.ivAvatar.setOnClickListener(v -> openAvatarPicker());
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

    private void applyAvatarUri(@Nullable String avatarUri) {
        if (binding == null || !isAdded() || getContext() == null || UiUtils.isBlank(avatarUri)) return;
        AvatarLoader.load(requireContext(), binding.ivAvatar, avatarUri);
    }

    private String getSavedAvatarUri() {
        return getContext() != null ? AvatarPreferences.getCurrentUserAvatar(requireContext()) : "";
    }

    private void setupAdminAccess() {
        if (binding == null) return;
        boolean canAccess = UserRoleHelper.canAccessAdminMode();
        binding.cardAdminCenter.setVisibility(canAccess ? View.VISIBLE : View.GONE);
        binding.cardAdminModeToggle.setVisibility(canAccess ? View.VISIBLE : View.GONE);
        if (!canAccess) return;

        binding.cardAdminCenter.setOnClickListener(v -> confirmSwitchToAdminMode());
        binding.switchAdminMode.setOnCheckedChangeListener(null);
        binding.switchAdminMode.setChecked(false);
        binding.switchAdminMode.setOnCheckedChangeListener((btn, checked) -> {
            if (checked) {
                btn.setChecked(false);
                confirmSwitchToAdminMode();
            }
        });
    }

    private void confirmSwitchToAdminMode() {
        if (!isAdded() || getContext() == null) return;
        new AlertDialog.Builder(requireContext())
                .setTitle("Chuyển sang Chế độ Quản trị?")
                .setMessage("Bạn sẽ truy cập vào các công cụ quản lý câu hỏi, đề thi và người dùng. "
                        + "Một số tính năng học tập sẽ tạm ẩn.")
                .setPositiveButton("Xác nhận", (dialog, which) -> {
                    Intent intent = new Intent(requireContext(), AdminActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void setupDevMenu() {
        if (!BuildConfig.DEBUG) return;
        binding.tvFullName.setOnLongClickListener(v -> {
            if (!isAdded() || getContext() == null) return true;
            new AlertDialog.Builder(requireContext())
                    .setTitle("[DEV] Công cụ kiểm thử")
                    .setItems(new String[]{"Thêm 50 lịch sử mẫu", "Xóa toàn bộ lịch sử"}, (d, which) -> {
                        if (which == 0) {
                            ExamHistoryRepository.getInstance().injectMockEntries(
                                    requireContext(), 50,
                                    () -> showSnackbar("[DEV] Đã thêm 50 bản ghi mẫu vào lịch sử"));
                        } else {
                            ExamHistoryRepository.getInstance().clearAll(
                                    requireContext(),
                                    () -> showSnackbar("[DEV] Đã xóa toàn bộ lịch sử"));
                        }
                    })
                    .setNegativeButton(R.string.btn_cancel, null)
                    .show();
            return true;
        });
    }

    private void showSnackbar(@NonNull String message) {
        if (binding != null && isAdded()) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_SHORT).show();
        }
    }

    private void navigateToLogin() {
        startActivity(new Intent(requireActivity(), LoginActivity.class));
        requireActivity().finishAffinity();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        gamificationCardBinder = null;
        binding = null;
    }
}
