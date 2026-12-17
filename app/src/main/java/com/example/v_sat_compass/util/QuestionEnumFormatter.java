package com.example.v_sat_compass.util;

import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.model.enums.QuestionStatus;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.enums.ReviewAction;

import java.util.Locale;

/**
 * Single source of truth for localized labels and semantic badge colors of question and exam enums.
 * Covers every {@link Difficulty}, {@link QuestionType} (including {@code MATCHING} and
 * {@code SHORT_ANSWER}), {@link QuestionStatus}, and {@link ReviewAction} value.
 */
public final class QuestionEnumFormatter {

    private QuestionEnumFormatter() {}

    // ─── Difficulty ──────────────────────────────────────────────────────────

    @StringRes
    public static int difficultyLabelRes(@Nullable Difficulty difficulty) {
        if (difficulty == null) {
            return 0;
        }
        switch (difficulty) {
            case EASY:
                return R.string.cq_difficulty_easy;
            case MEDIUM:
                return R.string.cq_difficulty_medium;
            case HARD:
                return R.string.cq_difficulty_hard;
            case VERY_HARD:
                return R.string.cq_difficulty_very_hard;
            default:
                return 0;
        }
    }

    @ColorRes
    public static int difficultyColorRes(@Nullable Difficulty difficulty) {
        if (difficulty == null) {
            return R.color.text_secondary;
        }
        switch (difficulty) {
            case EASY:
                return R.color.cq_difficulty_easy_bg;
            case MEDIUM:
                return R.color.cq_difficulty_medium_bg;
            case HARD:
                return R.color.cq_difficulty_hard_bg;
            case VERY_HARD:
                return R.color.cq_difficulty_very_hard_bg;
            default:
                return R.color.text_secondary;
        }
    }

    public static String difficultyLabel(@Nullable Difficulty difficulty) {
        if (difficulty == null) {
            return "";
        }
        switch (difficulty) {
            case EASY:
                return "Dễ";
            case MEDIUM:
                return "Trung bình";
            case HARD:
                return "Khó";
            case VERY_HARD:
                return "Rất khó";
            default:
                return "";
        }
    }

    // ─── QuestionType ────────────────────────────────────────────────────────

    @StringRes
    public static int questionTypeLabelRes(@Nullable QuestionType type) {
        if (type == null) {
            return 0;
        }
        switch (type) {
            case SINGLE_CHOICE:
                return R.string.cq_type_single_choice;
            case MULTIPLE_CHOICE:
                return R.string.cq_type_multiple_choice;
            case TRUE_FALSE:
                return R.string.cq_type_true_false;
            case MATCHING:
                return R.string.cq_type_matching;
            case SHORT_ANSWER:
                return R.string.cq_type_short_answer;
            case FILL_IN_BLANK:
                return R.string.cq_type_fill_in_blank;
            default:
                return 0;
        }
    }

    public static String questionTypeLabel(@Nullable QuestionType type) {
        if (type == null) {
            return "";
        }
        switch (type) {
            case SINGLE_CHOICE:
                return "1 đáp án";
            case MULTIPLE_CHOICE:
                return "Nhiều đáp án";
            case TRUE_FALSE:
                return "Đúng / Sai";
            case MATCHING:
                return "Ghép hợp";
            case SHORT_ANSWER:
                return "Trả lời ngắn";
            case FILL_IN_BLANK:
                return "Điền khuyết";
            default:
                return "";
        }
    }

    // ─── QuestionStatus ──────────────────────────────────────────────────────

    @StringRes
    public static int statusLabelRes(@Nullable QuestionStatus status) {
        if (status == null) {
            return 0;
        }
        switch (status) {
            case DRAFT:
                return R.string.cq_status_draft;
            case PENDING_REVIEW:
                return R.string.cq_status_pending_review;
            case NEEDS_REVISION:
                return R.string.cq_status_needs_revision;
            case APPROVED:
                return R.string.cq_status_approved;
            case PUBLISHED:
                return R.string.cq_status_published;
            case HIDDEN:
                return R.string.cq_status_hidden;
            case ARCHIVED:
                return R.string.cq_status_archived;
            default:
                return 0;
        }
    }

    @ColorRes
    public static int statusColorRes(@Nullable QuestionStatus status) {
        if (status == null) {
            return R.color.text_secondary;
        }
        switch (status) {
            case DRAFT:
                return R.color.cq_status_draft_bg;
            case PENDING_REVIEW:
                return R.color.cq_status_pending_review_bg;
            case NEEDS_REVISION:
                return R.color.cq_status_needs_revision_bg;
            case APPROVED:
                return R.color.cq_status_approved_bg;
            case PUBLISHED:
                return R.color.cq_status_published_bg;
            case HIDDEN:
                return R.color.cq_status_hidden_bg;
            case ARCHIVED:
                return R.color.cq_status_archived_bg;
            default:
                return R.color.text_secondary;
        }
    }

    public static String statusLabel(@Nullable QuestionStatus status) {
        if (status == null) {
            return "";
        }
        switch (status) {
            case DRAFT:
                return "Nháp";
            case PENDING_REVIEW:
                return "Đang chờ duyệt";
            case NEEDS_REVISION:
                return "Cần sửa";
            case APPROVED:
                return "Đã duyệt";
            case PUBLISHED:
                return "Đã xuất bản";
            case HIDDEN:
                return "Đã ẩn";
            case ARCHIVED:
                return "Đã lưu trữ";
            default:
                return "";
        }
    }

    public static String examStatusLabel(@Nullable String status) {
        if (status == null) {
            return "";
        }
        switch (status.trim().toUpperCase(Locale.ROOT)) {
            case "PUBLISHED":
                return "Đã xuất bản";
            case "DRAFT":
                return "Bản nháp";
            case "PENDING_REVIEW":
                return "Chờ duyệt";
            case "NEEDS_REVISION":
                return "Cần sửa";
            case "APPROVED":
                return "Đã duyệt";
            case "ARCHIVED":
                return "Lưu trữ";
            case "HIDDEN":
                return "Đang ẩn";
            default:
                return status;
        }
    }

    // ─── ReviewAction ────────────────────────────────────────────────────────

    @StringRes
    public static int reviewActionLabelRes(@Nullable ReviewAction action) {
        if (action == null) {
            return 0;
        }
        switch (action) {
            case APPROVE:
                return R.string.cqd_review_action_approve;
            case REQUEST_REVISION:
                return R.string.cqd_review_action_request_revision;
            case REJECT:
                return R.string.cqd_review_action_reject;
            default:
                return 0;
        }
    }

    @ColorRes
    public static int reviewActionColorRes(@Nullable ReviewAction action) {
        if (action == null) {
            return R.color.text_secondary;
        }
        switch (action) {
            case APPROVE:
                return R.color.success;
            case REQUEST_REVISION:
                return R.color.warning;
            case REJECT:
                return R.color.error;
            default:
                return R.color.text_secondary;
        }
    }

    public static String reviewActionLabel(@Nullable ReviewAction action) {
        if (action == null) {
            return "";
        }
        switch (action) {
            case APPROVE:
                return "Đã duyệt";
            case REQUEST_REVISION:
                return "Yêu cầu sửa";
            case REJECT:
                return "Đã từ chối";
            default:
                return "";
        }
    }

    // ─── View binding helper ─────────────────────────────────────────────────

    public static void bindEnumLabel(
            @Nullable TextView view,
            @StringRes int labelRes,
            @Nullable Enum<?> fallback
    ) {
        if (view == null) {
            return;
        }
        if (labelRes != 0) {
            view.setText(view.getContext().getString(labelRes));
        } else if (fallback != null) {
            view.setText(fallback.name());
        } else {
            view.setText("");
        }
    }
}
