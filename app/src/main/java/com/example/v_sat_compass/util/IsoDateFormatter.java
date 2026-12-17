package com.example.v_sat_compass.util;

import androidx.annotation.Nullable;

/**
 * Pure-Java ISO-8601 timestamp formatter for UI lists and detail metadata.
 */
public final class IsoDateFormatter {

    private static final int DATE_TIME_MINUTE_LENGTH = 16;

    private IsoDateFormatter() {}

    /**
     * Converts an ISO-8601 timestamp (e.g. {@code "2026-04-12T08:30:00Z"} or
     * {@code "2026-05-05T05:41:38.06159Z"}) into {@code "yyyy-MM-dd HH:mm"}.
     * Safely returns {@code ""} for null or blank inputs, and preserves shorter strings.
     */
    public static String formatDateTimeMinute(@Nullable String iso) {
        if (iso == null) {
            return "";
        }
        String trimmed = iso.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String cleaned = trimmed.replace('T', ' ');
        int dotIdx = cleaned.indexOf('.');
        if (dotIdx > 0) {
            cleaned = cleaned.substring(0, dotIdx);
        }
        if (cleaned.endsWith("Z") || cleaned.endsWith("z")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        return cleaned.length() >= DATE_TIME_MINUTE_LENGTH
                ? cleaned.substring(0, DATE_TIME_MINUTE_LENGTH)
                : cleaned;
    }
}
