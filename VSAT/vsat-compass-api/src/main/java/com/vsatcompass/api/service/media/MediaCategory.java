package com.vsatcompass.api.service.media;

import com.vsatcompass.api.exception.AppException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;

@Getter
@RequiredArgsConstructor
public enum MediaCategory {
    QUESTION_IMAGE(true, "images/questions"),
    AVATAR(true, "images/avatars"),
    EXAM_AUDIO(false, "audio/exams");

    private final boolean publicAsset;
    private final String keyPrefix;

    public static MediaCategory fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw AppException.badRequest("category không được để trống (QUESTION_IMAGE, AVATAR, EXAM_AUDIO)");
        }
        try {
            return MediaCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw AppException.badRequest(
                    "category không hợp lệ: " + raw + ". Giá trị hợp lệ: QUESTION_IMAGE, AVATAR, EXAM_AUDIO");
        }
    }
}
