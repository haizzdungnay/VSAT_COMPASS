package com.example.v_sat_compass.ui.admin.questions;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure-Java validator for admin question review comments (required/optional + 2,000-char limit).
 */
public final class ReviewCommentValidator {

    public static final int MAX_COMMENT_LENGTH = AdminReviewViewModel.MAX_COMMENT_LENGTH;

    public enum ErrorCode {
        NONE,
        REQUIRED,
        TOO_LONG
    }

    private ReviewCommentValidator() {}

    @NonNull
    public static ErrorCode validate(@Nullable String comment, boolean required) {
        if (required && (comment == null || comment.trim().isEmpty())) {
            return ErrorCode.REQUIRED;
        }
        if (comment != null && comment.length() > MAX_COMMENT_LENGTH) {
            return ErrorCode.TOO_LONG;
        }
        return ErrorCode.NONE;
    }

    @Nullable
    public static String errorMessageVi(@NonNull ErrorCode code) {
        if (code == ErrorCode.REQUIRED) {
            return "Vui lòng nhập bình luận";
        }
        if (code == ErrorCode.TOO_LONG) {
            return "Bình luận tối đa " + MAX_COMMENT_LENGTH + " ký tự";
        }
        return null;
    }

    @NonNull
    public static String normalize(@Nullable String comment) {
        return comment != null ? comment.trim() : "";
    }
}
