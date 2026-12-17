package com.example.v_sat_compass.ui.exam.session;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.AiExplainResponse;
import com.example.v_sat_compass.data.model.Ticket;
import com.example.v_sat_compass.data.repository.AiExplanationRepository;
import com.example.v_sat_compass.data.repository.TicketRepository;
import com.example.v_sat_compass.databinding.ActivityExamReviewBinding;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.UiUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Handles secondary user actions in {@link ExamReviewActivity}: AI tutor requests,
 * question-error ticket reporting, and the question navigation grid dialog.
 */
class ExamReviewActionsController {

    interface Host {
        boolean isStillAtQuestion(long questionId);
        void onSelectQuestionIndex(int position);
    }

    private final Activity activity;
    private final ActivityExamReviewBinding binding;
    private final AiExplanationRepository aiExplanationRepository;
    private final TicketRepository ticketRepository;
    private final BooleanSupplier isAlive;
    private final Host host;

    ExamReviewActionsController(
            @NonNull Activity activity,
            @NonNull ActivityExamReviewBinding binding,
            @NonNull AiExplanationRepository aiExplanationRepository,
            @NonNull TicketRepository ticketRepository,
            @NonNull BooleanSupplier isAlive,
            @NonNull Host host
    ) {
        this.activity = activity;
        this.binding = binding;
        this.aiExplanationRepository = aiExplanationRepository;
        this.ticketRepository = ticketRepository;
        this.isAlive = isAlive;
        this.host = host;
    }

    void resetAiExplanationState() {
        binding.cardAiExplanation.setVisibility(View.GONE);
        KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation, "");
        setAiButtonsEnabled(true);
        binding.btnAiExplain.setText(R.string.review_ai_btn);
    }

    void requestAiExplanation(long questionId, @Nullable Long selectedOptionId, @NonNull String mode) {
        if (!NetworkUtils.isOnline(activity)) {
            binding.cardAiExplanation.setVisibility(View.VISIBLE);
            KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation,
                    activity.getString(R.string.review_ai_offline));
            return;
        }
        binding.cardAiExplanation.setVisibility(View.VISIBLE);
        KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation,
                activity.getString(R.string.review_ai_loading));
        setAiButtonsEnabled(false);
        if ("EXPLAIN".equals(mode)) {
            binding.btnAiExplain.setText(R.string.review_ai_loading);
        }

        aiExplanationRepository.explain(questionId, selectedOptionId, mode, null,
                new AiExplanationRepository.ExplainCallback() {
                    @Override
                    public void onSuccess(AiExplainResponse response) {
                        if (!isAlive.getAsBoolean() || !host.isStillAtQuestion(questionId)) return;
                        String aiText = !UiUtils.isBlank(response.getExplanation())
                                ? response.getExplanation()
                                : activity.getString(R.string.review_ai_empty);
                        KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation, aiText);
                        setAiButtonsEnabled(true);
                        binding.btnAiExplain.setText(response.isCached()
                                ? R.string.review_ai_cached
                                : R.string.review_ai_btn);
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAlive.getAsBoolean() || !host.isStillAtQuestion(questionId)) return;
                        KaTeXHelper.renderOrText(binding.wvAiExplanationMath, binding.tvAiExplanation, message);
                        setAiButtonsEnabled(true);
                        binding.btnAiExplain.setText(R.string.review_ai_retry);
                    }
                });
    }

    void showReportDialog(long questionId) {
        EditText input = new EditText(activity);
        input.setHint(R.string.review_report_hint);
        input.setMinLines(3);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        int pad = UiUtils.dpToPx(activity, 16);
        input.setPadding(pad, UiUtils.dpToPx(activity, 8), pad, 0);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.review_report_title)
                .setView(input)
                .setPositiveButton(R.string.review_report_send, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String message = UiUtils.safeText(input);
            if (message.isEmpty()) {
                input.setError(activity.getString(R.string.review_report_empty_error));
                return;
            }
            submitReport(questionId, message, dialog);
        }));
        dialog.show();
    }

    void showQuestionGridDialog(
            @NonNull List<Long> questionIds,
            @NonNull Map<Long, Long> selectedAnswers,
            @NonNull Map<Long, Map<String, Object>> answerPayloads,
            int currentIndex
    ) {
        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_question_grid, null);
        Set<Long> answeredIds = ExamReviewEvaluator.computeAnsweredQuestionIds(
                selectedAnswers, answerPayloads);
        int answeredCount = 0;
        for (Long qId : questionIds) {
            if (answeredIds.contains(qId)) answeredCount++;
        }

        TextView tvAnswered = dialogView.findViewById(R.id.tvAnsweredCount);
        TextView tvBookmarked = dialogView.findViewById(R.id.tvBookmarkedCount);
        tvAnswered.setText(activity.getString(R.string.review_grid_answered, answeredCount, questionIds.size()));
        tvBookmarked.setText(activity.getString(R.string.review_grid_skipped, questionIds.size() - answeredCount));

        RecyclerView rvGrid = dialogView.findViewById(R.id.rvQuestionGrid);
        rvGrid.setLayoutManager(new GridLayoutManager(activity, 7));

        AlertDialog dialog = new AlertDialog.Builder(activity).setView(dialogView).create();
        rvGrid.setAdapter(new ReviewGridAdapter(
                questionIds, selectedAnswers, answeredIds, currentIndex,
                position -> {
                    dialog.dismiss();
                    host.onSelectQuestionIndex(position);
                }
        ));
        View btnSubmit = dialogView.findViewById(R.id.btnSubmitFromGrid);
        if (btnSubmit != null) btnSubmit.setVisibility(View.GONE);
        dialog.show();
    }

    private void submitReport(long questionId, String message, AlertDialog dialog) {
        binding.btnReportQuestion.setEnabled(false);
        ticketRepository.createTicket(questionId, message, new TicketRepository.TicketCallback() {
            @Override
            public void onSuccess(Ticket ticket) {
                if (!isAlive.getAsBoolean()) return;
                binding.btnReportQuestion.setEnabled(true);
                if (dialog.isShowing()) dialog.dismiss();
                Toast.makeText(activity, R.string.review_report_success, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAlive.getAsBoolean()) return;
                binding.btnReportQuestion.setEnabled(true);
                Toast.makeText(activity, errorMessage, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setAiButtonsEnabled(boolean enabled) {
        binding.btnAiExplain.setEnabled(enabled);
        binding.btnAiHint.setEnabled(enabled);
        binding.btnAiTrap.setEnabled(enabled);
    }
}
