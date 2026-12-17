package com.example.v_sat_compass.util;

import androidx.annotation.Nullable;

import java.util.Calendar;

/**
 * Pure-Java time-of-day greeting formatter shared between student home and admin dashboard.
 */
public final class GreetingFormatter {

    public static final String DEFAULT_STUDENT_NAME = "bạn";

    private GreetingFormatter() {}

    public static String timeOfDayPrefix(int hourOfDay) {
        if (hourOfDay < 12) {
            return "Chào buổi sáng";
        }
        if (hourOfDay < 18) {
            return "Chào buổi chiều";
        }
        return "Chào buổi tối";
    }

    public static String buildTimeOfDayGreeting(int hourOfDay, @Nullable String displayName) {
        return buildTimeOfDayGreeting(hourOfDay, displayName, DEFAULT_STUDENT_NAME);
    }

    public static String buildTimeOfDayGreeting(
            int hourOfDay,
            @Nullable String displayName,
            @Nullable String fallbackName
    ) {
        String safeFallback = UiUtils.isBlank(fallbackName)
                ? DEFAULT_STUDENT_NAME
                : fallbackName.trim();
        String resolvedName = UiUtils.isBlank(displayName)
                ? safeFallback
                : displayName.trim();
        return timeOfDayPrefix(hourOfDay) + ", " + resolvedName + "!";
    }

    public static String buildCurrentGreeting(
            @Nullable String displayName,
            @Nullable String fallbackName
    ) {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return buildTimeOfDayGreeting(hour, displayName, fallbackName);
    }
}
