package com.example.v_sat_compass.ui.admin.dashboard;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.AdminStats;
import com.example.v_sat_compass.data.repository.AdminDashboardRepository;
import com.example.v_sat_compass.databinding.FragmentAdminDashboardBinding;
import com.example.v_sat_compass.ui.admin.exam.AdminCreateExamActivity;
import com.example.v_sat_compass.ui.admin.questions.AdminQuestionBankFragment;
import com.example.v_sat_compass.ui.admin.tickets.AdminTicketActivity;
import com.example.v_sat_compass.ui.collaborator.CollaboratorCreateQuestionActivity;
import com.example.v_sat_compass.util.GreetingFormatter;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.OfflineDemoDataHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.example.v_sat_compass.util.UserRoleHelper;

public class AdminDashboardFragment extends Fragment {

    private FragmentAdminDashboardBinding binding;
    private final AdminDashboardRepository dashboardRepository = new AdminDashboardRepository();
    private View[] chartBars;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAdminDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        chartBars = new View[]{
                binding.barDay0, binding.barDay1, binding.barDay2, binding.barDay3,
                binding.barDay4, binding.barDay5, binding.barDay6
        };

        setGreeting();
        showStatsUnavailable();
        loadStats();
        setupQuickActions();
    }

    private void setGreeting() {
        binding.tvGreeting.setText(
                GreetingFormatter.buildCurrentGreeting(UserRoleHelper.getFullName(), "Admin"));
    }

    private void showStatsUnavailable() {
        if (binding == null || !isAdded()) {
            return;
        }
        String dash = getString(R.string.admin_stats_unavailable);
        binding.tvPendingQuestions.setText(dash);
        binding.tvRevenue.setText(dash);
        binding.tvTickets.setText(dash);
    }

    private void loadStats() {
        if (getContext() != null && !NetworkUtils.isOnline(requireContext())) {
            AdminStats demo = OfflineDemoDataHelper.getDemoAdminStats();
            if (demo != null) {
                bindStats(demo);
                Toast.makeText(requireContext(), R.string.offline_demo_mode, Toast.LENGTH_SHORT).show();
            } else {
                showStatsUnavailable();
            }
            return;
        }
        dashboardRepository.loadDashboardStats(new AdminDashboardRepository.StatsCallback() {
            @Override
            public void onSuccess(AdminStats stats) {
                if (binding == null || !isAdded()) {
                    return;
                }
                if (stats != null) {
                    bindStats(stats);
                } else {
                    showStatsUnavailable();
                    Toast.makeText(requireContext(), R.string.admin_stats_load_error,
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(String message) {
                if (binding == null || !isAdded()) {
                    return;
                }
                showStatsUnavailable();
                Toast.makeText(requireContext(), R.string.admin_stats_load_error,
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void bindStats(@NonNull AdminStats stats) {
        binding.tvPendingQuestions.setText(String.valueOf(stats.getPendingQuestions()));
        binding.tvRevenue.setText(formatRevenue(stats.getRevenueToday()));
        binding.tvTickets.setText(String.valueOf(stats.getErrorTickets()));
        bindChart(stats.getSessionsLast7Days());
    }

    private void bindChart(@Nullable int[] sessionsLast7Days) {
        if (chartBars == null || sessionsLast7Days == null || sessionsLast7Days.length != 7) {
            binding.cardChart.setVisibility(View.GONE);
            return;
        }
        int max = 0;
        int sum = 0;
        for (int value : sessionsLast7Days) {
            max = Math.max(max, value);
            sum += value;
        }
        if (sum == 0) {
            binding.cardChart.setVisibility(View.GONE);
            return;
        }
        binding.cardChart.setVisibility(View.VISIBLE);
        int maxHeightPx = UiUtils.dpToPx(requireContext(), 110);
        int minHeightPx = UiUtils.dpToPx(requireContext(), 8);
        for (int i = 0; i < chartBars.length; i++) {
            View bar = chartBars[i];
            int height = max > 0
                    ? Math.max((int) (maxHeightPx * (sessionsLast7Days[i] / (float) max)), minHeightPx)
                    : minHeightPx;
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bar.getLayoutParams();
            lp.height = height;
            bar.setLayoutParams(lp);
        }
    }

    private void setupQuickActions() {
        binding.cardCreateQuestion.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CollaboratorCreateQuestionActivity.class)));

        binding.cardCreateExam.setOnClickListener(v -> {
            if (UserRoleHelper.canReviewAndCreateExam()) {
                startActivity(new Intent(requireContext(), AdminCreateExamActivity.class));
            }
        });

        binding.cardReviewQuestions.setOnClickListener(v -> {
            if (UserRoleHelper.canReviewAndCreateExam()) {
                requireActivity().getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.admin_nav_host_fragment,
                                AdminQuestionBankFragment.newInstance("PENDING_REVIEW"))
                        .addToBackStack(null)
                        .commit();
            }
        });

        binding.tvTickets.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AdminTicketActivity.class)));

        if (UserRoleHelper.isCollaborator()) {
            binding.cardCreateExam.setVisibility(View.GONE);
            binding.cardReviewQuestions.setVisibility(View.GONE);
        }
    }

    private String formatRevenue(long amount) {
        if (amount >= 1_000_000_000) return (amount / 1_000_000_000) + "B";
        if (amount >= 1_000_000)     return (amount / 1_000_000) + "M";
        if (amount >= 1_000)         return (amount / 1_000) + "K";
        return String.valueOf(amount);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        chartBars = null;
        binding = null;
    }
}
