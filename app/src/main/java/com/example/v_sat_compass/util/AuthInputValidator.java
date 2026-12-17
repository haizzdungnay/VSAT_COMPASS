package com.example.v_sat_compass.util;

import androidx.annotation.Nullable;

import java.util.regex.Pattern;

/**
 * Pure-Java authentication input validation shared across login, registration,
 * password reset, email verification, and profile management screens.
 */
public final class AuthInputValidator {

    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_EMAIL_LENGTH = 255;
    public static final int MIN_FULL_NAME_LENGTH = 2;

    private static final Pattern HAS_ASCII_LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern HAS_DIGIT = Pattern.compile("\\d");
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[a-zA-Z0-9+._%\\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\\-]{0,64}(\\.[a-zA-Z0-9][a-zA-Z0-9\\-]{0,25})+$"
    );
    private static final Pattern OTP_PATTERN = Pattern.compile("^[0-9]{6}$");

    private AuthInputValidator() {}

    public static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * Password must be at least 8 characters long and contain both ASCII letters and digits.
     */
    public static boolean isValidPassword(@Nullable String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            return false;
        }
        return HAS_ASCII_LETTER.matcher(password).find()
                && HAS_DIGIT.matcher(password).find();
    }

    /**
     * Validates an email address without depending on {@code android.util.Patterns}
     * so unit tests can run on the local JVM.
     */
    public static boolean isValidEmail(@Nullable String email) {
        if (email == null || email.isEmpty() || email.length() > MAX_EMAIL_LENGTH) {
            return false;
        }
        return EMAIL_PATTERN.matcher(email).matches();
    }

    /**
     * Validates a 6-digit numeric OTP code.
     */
    public static boolean isValidOtpCode(@Nullable String code) {
        return code != null && OTP_PATTERN.matcher(code).matches();
    }

    public static boolean isValidFullName(@Nullable String fullName) {
        return fullName != null && fullName.trim().length() >= MIN_FULL_NAME_LENGTH;
    }
}
