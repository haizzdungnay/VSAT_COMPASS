package com.example.v_sat_compass.ui.exam.session;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.v_sat_compass.R;

/**
 * Dialog builders for {@link ExamSessionActivity} (submit confirmation, question navigation grid,
 * exit confirmation, and empty-exam alert).
 */
final class ExamSessionDialogs {

    private ExamSessionDialogs() {}

    static void showSubmitConfirmation(
            @NonNull Activity activity,
            @NonNull ExamSessionStateStore state,
            @NonNull Runnable onConfirmSubmit
    ) {
        int answered = state.countAnswered();
        int total = state.getTotalQuestions();
        int unanswered = Math.max(0, total - answered);
        String msg = "Bạn đã làm " + answered + "/" + total + " câu.";
        if (unanswered > 0) {
            msg += "\nCòn " + unanswered + " câu chưa trả lời.";
        }
        msg += "\n\nBạn có chắc chắn muốn nộp bài?";

        new AlertDialog.Builder(activity)
                .setTitle("Nộp bài")
                .setMessage(msg)
                .setPositiveButton("Nộp bài", (d, w) -> onConfirmSubmit.run())
                .setNegativeButton("Hủy", null)
                .show();
    }

    static void showQuestionGrid(
            @NonNull Activity activity,
            @NonNull ExamSessionStateStore state,
            @NonNull QuestionGridAdapter.OnQuestionClickListener onQuestionSelect,
            @NonNull Runnable onSubmitClick
    ) {
        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_question_grid, null);
        TextView tvAnswered = dialogView.findViewById(R.id.tvAnsweredCount);
        TextView tvBookmarked = dialogView.findViewById(R.id.tvBookmarkedCount);
        tvAnswered.setText("Đã làm: " + state.countAnswered() + "/" + state.getTotalQuestions());
        tvBookmarked.setText("Đã đánh dấu: " + state.getBookmarkedQuestions().size());

        RecyclerView rvGrid = dialogView.findViewById(R.id.rvQuestionGrid);
        rvGrid.setLayoutManager(new GridLayoutManager(activity, 7));

        AlertDialog dialog = new AlertDialog.Builder(activity).setView(dialogView).create();
        rvGrid.setAdapter(new QuestionGridAdapter(
                state.getTotalQuestions(),
                state.getQuestionIds(),
                state.getSelectedAnswers(),
                state.getBookmarkedQuestions(),
                state.getCurrentIndex(),
                position -> {
                    dialog.dismiss();
                    onQuestionSelect.onQuestionClick(position);
                }
        ));
        dialogView.findViewById(R.id.btnSubmitFromGrid).setOnClickListener(v -> {
            dialog.dismiss();
            onSubmitClick.run();
        });
        dialog.show();
    }

    static void showExitConfirmation(
            @NonNull Activity activity,
            @NonNull Runnable onSubmitAndExit,
            @NonNull Runnable onExitWithoutSubmit
    ) {
        new AlertDialog.Builder(activity)
                .setTitle("Thoát bài thi")
                .setMessage("Bài thi chưa được nộp. Bạn muốn làm gì?")
                .setPositiveButton("Nộp và thoát", (d, w) -> onSubmitAndExit.run())
                .setNegativeButton("Tiếp tục thi", null)
                .setNeutralButton("Thoát không nộp", (d, w) -> onExitWithoutSubmit.run())
                .show();
    }

    static void showEmptyExamAndExit(
            @NonNull Activity activity,
            @Nullable String message,
            @NonNull Runnable onExit
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("Không thể mở đề thi")
                .setMessage(message != null ? message : "Đề thi này hiện chưa có câu hỏi nào.")
                .setCancelable(false)
                .setPositiveButton("Quay lại", (d, w) -> onExit.run())
                .show();
    }
}
