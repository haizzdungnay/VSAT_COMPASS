package com.example.v_sat_compass.ui.exam;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.repository.ExamRepository;
import com.example.v_sat_compass.databinding.ActivityExamDetailBinding;
import com.example.v_sat_compass.ui.commerce.VietQrCheckoutDialog;
import com.example.v_sat_compass.ui.exam.session.ExamSessionActivity;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.QuestionEnumFormatter;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.example.v_sat_compass.util.UserRoleHelper;

import java.util.Locale;

public class ExamDetailActivity extends AppCompatActivity {

    private static final String PREF_SAVED_EXAMS = "vsat_saved_exams";

    private ActivityExamDetailBinding binding;
    private boolean isSaved = false;
    private long examId;
    private String title;
    private String description;
    private String subject;
    private String difficulty;
    private String pricingType;
    private Long price;
    private Boolean hasAccess;
    private String examMode;
    private int totalQuestions;
    private int durationMinutes;
    private final boolean backendExamContent = ApiClient.USE_BACKEND_EXAM_CONTENT;

    @NonNull
    public static Intent createIntent(@NonNull Context context, @NonNull Exam exam) {
        Intent intent = new Intent(context, ExamDetailActivity.class);
        intent.putExtra("exam_id", exam.getId());
        intent.putExtra("exam_title", exam.getTitle());
        intent.putExtra("exam_description", exam.getDescription());
        intent.putExtra("exam_subject", exam.getSubjectName());
        intent.putExtra("exam_difficulty", exam.getDifficulty());
        intent.putExtra("total_questions", exam.getTotalQuestions());
        intent.putExtra("duration_minutes", exam.getDurationMinutes());
        intent.putExtra("exam_pricing_type", exam.getPricingType());
        if (exam.getPrice() != null) {
            intent.putExtra("exam_price", exam.getPrice());
        }
        if (exam.getHasAccess() != null) {
            intent.putExtra("exam_has_access", exam.getHasAccess());
        }
        if (exam.getExamMode() != null) {
            intent.putExtra("exam_mode", exam.getExamMode());
        }
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityExamDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        examId = getIntent().getLongExtra("exam_id", 0);
        title = getIntent().getStringExtra("exam_title");
        description = getIntent().getStringExtra("exam_description");
        subject = getIntent().getStringExtra("exam_subject");
        difficulty = getIntent().getStringExtra("exam_difficulty");
        pricingType = getIntent().getStringExtra("exam_pricing_type");
        if (getIntent().hasExtra("exam_price")) {
            long p = getIntent().getLongExtra("exam_price", 0L);
            if (p > 0L) {
                price = p;
            }
        }
        if (getIntent().hasExtra("exam_has_access")) {
            hasAccess = getIntent().getBooleanExtra("exam_has_access", false);
        }
        examMode = getIntent().getStringExtra("exam_mode");
        totalQuestions = getIntent().getIntExtra("total_questions", 0);
        durationMinutes = getIntent().getIntExtra("duration_minutes", 60);

        isSaved = loadSavedState();
        applyBookmarkVisual();
        renderExamDetail();
        if (backendExamContent) {
            loadBackendDetail();
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnShare.setOnClickListener(v -> shareExam());
        binding.btnBookmark.setOnClickListener(v -> toggleSave());

        binding.btnStartExam.setOnClickListener(v -> {
            if (!isExamAccessible()) {
                VietQrCheckoutDialog.show(this, examId, title, pricingType, price, () -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    hasAccess = true;
                    renderExamDetail();
                    if (backendExamContent) {
                        loadBackendDetail();
                    }
                });
                return;
            }
            Intent intent = new Intent(this, ExamSessionActivity.class);
            intent.putExtra("exam_id", examId);
            String resolvedTitle = !UiUtils.isBlank(title)
                    ? title.trim()
                    : (subject != null ? subject : "Đề thi");
            intent.putExtra("exam_title", resolvedTitle);
            intent.putExtra("exam_subject", subject != null ? subject : "");
            intent.putExtra("duration_minutes", durationMinutes);
            intent.putExtra("total_questions", totalQuestions);
            if (!UiUtils.isBlank(examMode)) {
                intent.putExtra("exam_mode", examMode.trim());
            }
            startActivity(intent);
            finish();
        });
    }

    private boolean isExamAccessible() {
        boolean isFree = pricingType == null || "FREE".equalsIgnoreCase(pricingType.trim());
        return isFree || Boolean.TRUE.equals(hasAccess);
    }

    private void shareExam() {
        String safeTitle = !UiUtils.isBlank(title) ? title.trim() : "Đề thi V-SAT";
        String safeSubject = !UiUtils.isBlank(subject) ? (" — Môn " + subject.trim()) : "";
        String shareBody = "Luyện đề \"" + safeTitle + "\"" + safeSubject
                + " (" + totalQuestions + " câu, " + durationMinutes + " phút) trên V-SAT Compass!";
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_SUBJECT, safeTitle);
        sendIntent.putExtra(Intent.EXTRA_TEXT, shareBody);
        startActivity(Intent.createChooser(sendIntent, "Chia sẻ đề thi"));
    }

    private void loadBackendDetail() {
        if (!NetworkUtils.isOnline(this)) {
            loadLocalFallback(null);
            return;
        }
        ExamRepository.getInstance().loadExamDetail(examId, new ExamRepository.ExamCallback() {
            @Override
            public void onSuccess(Exam exam) {
                if (binding == null || isFinishing() || isDestroyed()) {
                    return;
                }
                applyExam(exam);
            }

            @Override
            public void onError(String message) {
                if (binding == null || isFinishing() || isDestroyed()) {
                    return;
                }
                loadLocalFallback(message);
            }
        });
    }

    private void loadLocalFallback(@Nullable String message) {
        if (binding == null || isFinishing() || isDestroyed()) {
            return;
        }
        Toast.makeText(this,
                message != null ? message : getString(R.string.exam_offline_fallback),
                Toast.LENGTH_SHORT).show();
        Exam exam = ExamRepository.getInstance().getLocalExamDetail(this, examId);
        if (exam != null) {
            applyExam(exam);
        } else {
            Toast.makeText(this, getString(R.string.exam_not_found_offline), Toast.LENGTH_SHORT).show();
        }
    }

    private void applyExam(@Nullable Exam exam) {
        if (exam == null) {
            return;
        }
        if (exam.getTitle() != null) title = exam.getTitle();
        if (exam.getDescription() != null) description = exam.getDescription();
        if (exam.getSubjectName() != null) subject = exam.getSubjectName();
        if (exam.getDifficulty() != null) difficulty = exam.getDifficulty();
        if (exam.getPricingType() != null) pricingType = exam.getPricingType();
        if (exam.getPrice() != null) price = exam.getPrice();
        if (exam.getHasAccess() != null) hasAccess = exam.getHasAccess();
        if (exam.getExamMode() != null) examMode = exam.getExamMode();
        if (exam.getTotalQuestions() > 0) totalQuestions = exam.getTotalQuestions();
        if (exam.getDurationMinutes() > 0) durationMinutes = exam.getDurationMinutes();
        renderExamDetail();
    }

    private void renderExamDetail() {
        binding.tvExamTitle.setText(title != null ? title : "Đề thi");
        binding.tvExamSubject.setText(subject != null ? subject : "");
        binding.tvDuration.setText("Thời gian: " + durationMinutes + " phút");
        binding.tvQuestionCount.setText("Số câu: " + totalQuestions);
        binding.tvDifficulty.setText(getString(R.string.exam_difficulty_format, formatDifficulty(difficulty)));
        binding.tvDescription.setText(!UiUtils.isBlank(description)
                ? description
                : getString(R.string.exam_description_empty));

        boolean isFree = pricingType == null || "FREE".equalsIgnoreCase(pricingType.trim());
        boolean accessible = isExamAccessible();
        if (isFree) {
            binding.tvPricingBadge.setText(R.string.exam_badge_free);
        } else if (accessible) {
            binding.tvPricingBadge.setText("Đã sở hữu");
        } else if (price != null && price > 0L) {
            binding.tvPricingBadge.setText("Trả phí • " + Exam.formatVnd(price));
        } else if ("PACKAGE".equalsIgnoreCase(pricingType)) {
            binding.tvPricingBadge.setText("Gói luyện thi");
        } else {
            binding.tvPricingBadge.setText("Trả phí");
        }

        if (accessible) {
            binding.btnStartExam.setText("Bắt đầu thi ngay");
            binding.btnStartExam.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.primary)));
        } else {
            binding.btnStartExam.setText("Mở khóa đề thi");
            binding.btnStartExam.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.warning)));
        }
    }

    private String formatDifficulty(@Nullable String raw) {
        if (UiUtils.isBlank(raw)) {
            return getString(R.string.exam_difficulty_default);
        }
        String trimmed = raw.trim();
        try {
            Difficulty parsed = Difficulty.valueOf(trimmed.toUpperCase(Locale.ROOT));
            int labelRes = QuestionEnumFormatter.difficultyLabelRes(parsed);
            if (labelRes != 0) {
                return getString(labelRes);
            }
        } catch (IllegalArgumentException ignored) {
            // Custom or localized difficulty label returned by backend; display verbatim.
        }
        return trimmed;
    }

    private String bookmarkPrefKey() {
        return "saved_" + UserRoleHelper.getUserId() + "_" + examId;
    }

    private boolean loadSavedState() {
        SharedPreferences prefs = getSharedPreferences(PREF_SAVED_EXAMS, MODE_PRIVATE);
        return prefs.getBoolean(bookmarkPrefKey(), false);
    }

    private void persistSavedState(boolean saved) {
        SharedPreferences prefs = getSharedPreferences(PREF_SAVED_EXAMS, MODE_PRIVATE);
        prefs.edit().putBoolean(bookmarkPrefKey(), saved).apply();
    }

    private void applyBookmarkVisual() {
        binding.btnBookmark.setAlpha(isSaved ? 1.0f : 0.6f);
        binding.btnBookmark.setColorFilter(ContextCompat.getColor(
                this, isSaved ? R.color.warning : android.R.color.white));
    }

    private void toggleSave() {
        isSaved = !isSaved;
        persistSavedState(isSaved);
        applyBookmarkVisual();
        Toast.makeText(this, isSaved ? "Đã lưu đề thi" : "Đã bỏ lưu đề thi", Toast.LENGTH_SHORT).show();
    }
}
