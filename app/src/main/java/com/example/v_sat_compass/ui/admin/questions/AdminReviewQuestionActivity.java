package com.example.v_sat_compass.ui.admin.questions;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.QuestionStatus;
import com.example.v_sat_compass.data.model.question.QuestionResponse;
import com.example.v_sat_compass.data.repository.Resource;
import com.example.v_sat_compass.databinding.ActivityAdminReviewQuestionBinding;
import com.example.v_sat_compass.ui.common.QuestionDetailReadOnlyBinder;
import com.example.v_sat_compass.ui.common.ReviewHistoryViewBinder;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.snackbar.Snackbar;

public class AdminReviewQuestionActivity extends AppCompatActivity {

    public static final String EXTRA_QUESTION_ID = "question_id";

    private ActivityAdminReviewQuestionBinding binding;
    private AdminReviewViewModel viewModel;
    private QuestionDetailReadOnlyBinder.Views readOnlyViews;
    private ReviewHistoryViewBinder reviewHistoryBinder;
    private Long questionId;
    private boolean inFlight;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdminReviewQuestionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        viewModel = new ViewModelProvider(this).get(AdminReviewViewModel.class);
        questionId = getIntent().getLongExtra(EXTRA_QUESTION_ID, -1L);

        readOnlyViews = new QuestionDetailReadOnlyBinder.Views(
                binding.textQuestionCode,
                binding.textStatusBadge,
                binding.textDifficultyBadge,
                binding.textQuestionTypeBadge,
                binding.textSubject,
                binding.textTopic,
                binding.textSubtopic,
                binding.textQuestionText,
                binding.containerOptionViews,
                binding.sectionExplanation,
                binding.textExplanation,
                binding.textSource,
                binding.textTags,
                binding.textImageUrl,
                binding.textCreatedBy,
                binding.textReviewedBy,
                binding.textCreatedAt,
                binding.textUpdatedAt,
                binding.textVersion
        );
        reviewHistoryBinder = new ReviewHistoryViewBinder(
                binding.cardReviewHistory,
                binding.reviewHistoryBody,
                binding.containerReviewHistory
        );

        setupActions();
        observeViewModel();

        if (!isValidQuestionId()) {
            showError(getString(R.string.cqd_error_missing_id), false);
            return;
        }
        viewModel.loadDetail(questionId);
    }

    private void setupActions() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnRetry.setOnClickListener(v -> {
            if (isValidQuestionId()) {
                viewModel.loadDetail(questionId);
            }
        });
        binding.btnApprove.setOnClickListener(v -> ReviewCommentDialog.show(
                this,
                "Duyệt câu hỏi",
                "Bình luận tùy chọn",
                "Duyệt",
                false,
                comment -> viewModel.approve(questionId, comment)
        ));
        binding.btnRequestRevision.setOnClickListener(v -> ReviewCommentDialog.show(
                this,
                "Yêu cầu sửa",
                "Nhập yêu cầu chỉnh sửa",
                "Gửi yêu cầu",
                true,
                comment -> viewModel.requestRevision(questionId, comment)
        ));
        binding.btnReject.setOnClickListener(v -> ReviewCommentDialog.show(
                this,
                "Từ chối câu hỏi",
                "Nhập lý do từ chối",
                "Từ chối",
                true,
                comment -> viewModel.reject(questionId, comment)
        ));
    }

    private void observeViewModel() {
        viewModel.getDetailState().observe(this, resource -> {
            if (resource == null) {
                return;
            }
            if (resource.getStatus() == Resource.Status.LOADING) {
                showLoading();
            } else if (resource.getStatus() == Resource.Status.SUCCESS) {
                setInFlight(false);
                renderQuestion(resource.getData());
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                setInFlight(false);
                showError(resource.getMessage(), true);
            }
        });

        viewModel.getActionState().observe(this, resource -> {
            if (resource == null) {
                return;
            }
            if (resource.getStatus() == Resource.Status.LOADING) {
                setInFlight(true);
            } else if (resource.getStatus() == Resource.Status.SUCCESS) {
                setInFlight(false);
                Toast.makeText(this, "Đã cập nhật trạng thái câu hỏi", Toast.LENGTH_SHORT).show();
                setResult(Activity.RESULT_OK);
                finish();
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                setInFlight(false);
                Snackbar.make(binding.getRoot(), messageOrGeneric(resource.getMessage()),
                        Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void showLoading() {
        binding.progressLoading.setVisibility(View.VISIBLE);
        binding.errorContainer.setVisibility(View.GONE);
        binding.contentScroll.setVisibility(View.GONE);
        binding.actionContainer.setVisibility(View.GONE);
        binding.textReadOnlyBanner.setVisibility(View.GONE);
    }

    private void showError(@Nullable String message, boolean canRetry) {
        binding.progressLoading.setVisibility(View.GONE);
        binding.contentScroll.setVisibility(View.GONE);
        binding.actionContainer.setVisibility(View.GONE);
        binding.textReadOnlyBanner.setVisibility(View.GONE);
        binding.errorContainer.setVisibility(View.VISIBLE);
        binding.btnRetry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
        binding.textErrorMessage.setText(messageOrGeneric(message));
    }

    private void renderQuestion(@Nullable QuestionResponse question) {
        if (question == null) {
            showError(getString(R.string.cqd_error_load), true);
            return;
        }
        binding.progressLoading.setVisibility(View.GONE);
        binding.errorContainer.setVisibility(View.GONE);
        binding.contentScroll.setVisibility(View.VISIBLE);

        QuestionDetailReadOnlyBinder.bind(this, readOnlyViews, question, "Không có đáp án");
        reviewHistoryBinder.bind(this, question.getReviewHistory(), false, false);
        renderActions(question.getStatus());
    }

    private void renderActions(@Nullable QuestionStatus status) {
        boolean reviewable = status == QuestionStatus.PENDING_REVIEW;
        binding.actionContainer.setVisibility(reviewable ? View.VISIBLE : View.GONE);
        binding.textReadOnlyBanner.setVisibility(reviewable ? View.GONE : View.VISIBLE);
        if (!reviewable) {
            binding.textReadOnlyBanner.setText(statusBannerText(status));
        }
        updateActionEnabled();
    }

    private void setInFlight(boolean loading) {
        inFlight = loading;
        binding.progressLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        updateActionEnabled();
    }

    private void updateActionEnabled() {
        boolean enabled = !inFlight;
        binding.btnApprove.setEnabled(enabled);
        binding.btnRequestRevision.setEnabled(enabled);
        binding.btnReject.setEnabled(enabled);
        binding.btnRetry.setEnabled(enabled);
    }

    private String statusBannerText(@Nullable QuestionStatus status) {
        if (status == QuestionStatus.APPROVED) {
            return getString(R.string.cqd_status_banner_approved);
        }
        if (status == QuestionStatus.PUBLISHED) {
            return getString(R.string.cqd_status_banner_published);
        }
        if (status == QuestionStatus.HIDDEN) {
            return getString(R.string.cqd_status_banner_hidden);
        }
        if (status == QuestionStatus.ARCHIVED) {
            return getString(R.string.cqd_status_banner_archived);
        }
        if (status == QuestionStatus.NEEDS_REVISION) {
            return getString(R.string.cq_status_needs_revision);
        }
        if (status == QuestionStatus.DRAFT) {
            return getString(R.string.cq_status_draft);
        }
        return "";
    }

    private boolean isValidQuestionId() {
        return questionId != null && questionId > 0L;
    }

    private String messageOrGeneric(@Nullable String message) {
        return !UiUtils.isBlank(message) ? message : getString(R.string.cqd_error_generic);
    }
}
