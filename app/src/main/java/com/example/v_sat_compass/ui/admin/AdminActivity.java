package com.example.v_sat_compass.ui.admin;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.example.v_sat_compass.MainActivity;
import com.example.v_sat_compass.R;
import com.example.v_sat_compass.databinding.ActivityAdminBinding;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UserRoleHelper;

/**
 * Activity chính cho chế độ Quản trị.
 * Chứa bottom navigation: Tổng quan | Ngân hàng | Đề thi | Người dùng
 *
 * Quyền truy cập:
 *   - COLLABORATOR   → Chỉ thấy tab Ngân hàng (câu hỏi của mình)
 *   - CONTENT_ADMIN  → Ngân hàng + Đề thi + Tổng quan
 *   - SUPER_ADMIN    → Toàn bộ 4 tab
 */
public class AdminActivity extends AppCompatActivity {

    private ActivityAdminBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdgeWithBottomNav(this, binding.bannerAdminMode, binding.adminBottomNav);

        setupNavigation();
        setupAdminBanner();
        applyRoleBasedAccess();
    }

    private void setupNavigation() {
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.admin_nav_host_fragment);
        if (navHostFragment == null) return;

        NavController navController = navHostFragment.getNavController();
        navController.setGraph(UserRoleHelper.isCollaborator()
                ? R.navigation.admin_navigation_collaborator
                : R.navigation.admin_navigation);
        NavigationUI.setupWithNavController(binding.adminBottomNav, navController);
    }

    private void setupAdminBanner() {
        binding.tvSwitchToStudent.setOnClickListener(v -> showSwitchToStudentDialog());
    }

    private void applyRoleBasedAccess() {
        // COLLABORATOR: chỉ giữ tab Ngân hàng câu hỏi (ẩn Tổng quan, Đề thi, Người dùng)
        if (UserRoleHelper.isCollaborator()) {
            binding.adminBottomNav.getMenu().findItem(R.id.nav_admin_dashboard).setVisible(false);
            binding.adminBottomNav.getMenu().findItem(R.id.nav_admin_exams).setVisible(false);
            binding.adminBottomNav.getMenu().findItem(R.id.nav_admin_users).setVisible(false);
        }

        // CONTENT_ADMIN: ẩn tab Người dùng (chỉ SUPER_ADMIN mới quản lý user)
        if (UserRoleHelper.isContentAdmin()) {
            binding.adminBottomNav.getMenu().findItem(R.id.nav_admin_users).setVisible(false);
        }
    }

    private void showSwitchToStudentDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Chuyển sang Chế độ Thí sinh?")
                .setMessage("Bạn sẽ rời khỏi khu vực quản trị và trở về giao diện thí sinh.")
                .setPositiveButton("Xác nhận", (dialog, which) -> switchToStudentMode())
                .setNegativeButton("Huỷ", null)
                .show();
    }

    private void switchToStudentMode() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        // Nếu đang ở tab đầu tiên thì hỏi xác nhận thoát
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.admin_nav_host_fragment);
        if (navHostFragment != null) {
            NavController navController = navHostFragment.getNavController();
            int rootId = UserRoleHelper.isCollaborator()
                    ? R.id.nav_admin_questions
                    : R.id.nav_admin_dashboard;
            if (navController.getCurrentDestination() != null
                    && navController.getCurrentDestination().getId() == rootId) {
                showSwitchToStudentDialog();
                return;
            }
        }
        super.onBackPressed();
    }
}
