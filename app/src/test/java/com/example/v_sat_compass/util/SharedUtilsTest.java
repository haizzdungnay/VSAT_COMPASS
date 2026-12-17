package com.example.v_sat_compass.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SharedUtilsTest {

    // ─── IsoDateFormatter ────────────────────────────────────────────────────

    @Test
    public void isoDateFormatter_formatsStandardIsoWithZ() {
        assertEquals("2026-04-12 08:30",
                IsoDateFormatter.formatDateTimeMinute("2026-04-12T08:30:00Z"));
        assertEquals("2026-12-31 23:59",
                IsoDateFormatter.formatDateTimeMinute("2026-12-31T23:59:59z"));
    }

    @Test
    public void isoDateFormatter_formatsIsoWithFractionalSeconds() {
        assertEquals("2026-05-05 05:41",
                IsoDateFormatter.formatDateTimeMinute("2026-05-05T05:41:38.06159Z"));
        assertEquals("2026-05-05 05:41",
                IsoDateFormatter.formatDateTimeMinute("2026-05-05T05:41:38.123+07:00"));
    }

    @Test
    public void isoDateFormatter_formatsIsoWithTimezoneOffset() {
        assertEquals("2026-04-12 15:45",
                IsoDateFormatter.formatDateTimeMinute("2026-04-12T15:45:00+07:00"));
        assertEquals("2026-04-12 09:05",
                IsoDateFormatter.formatDateTimeMinute("2026-04-12T09:05:12-05:00"));
    }

    @Test
    public void isoDateFormatter_preservesShortStringAndTrimsWhitespace() {
        assertEquals("2026-04-12", IsoDateFormatter.formatDateTimeMinute("2026-04-12"));
        assertEquals("2026-04-12 08:30", IsoDateFormatter.formatDateTimeMinute("  2026-04-12T08:30Z  "));
        assertEquals("2026", IsoDateFormatter.formatDateTimeMinute(" 2026 "));
    }

    @Test
    public void isoDateFormatter_nullAndBlankReturnEmpty() {
        assertEquals("", IsoDateFormatter.formatDateTimeMinute(null));
        assertEquals("", IsoDateFormatter.formatDateTimeMinute(""));
        assertEquals("", IsoDateFormatter.formatDateTimeMinute("    "));
    }

    // ─── AuthInputValidator ──────────────────────────────────────────────────

    @Test
    public void authValidator_isValidPassword_acceptsValidPasswords() {
        assertTrue(AuthInputValidator.isValidPassword("Abcdef12"));
        assertTrue(AuthInputValidator.isValidPassword("a1234567"));
        assertTrue(AuthInputValidator.isValidPassword("Pass1234!@#"));
        assertTrue(AuthInputValidator.isValidPassword("Z0000000"));
    }

    @Test
    public void authValidator_isValidPassword_rejectsTooShortOrNull() {
        assertFalse(AuthInputValidator.isValidPassword(null));
        assertFalse(AuthInputValidator.isValidPassword(""));
        assertFalse(AuthInputValidator.isValidPassword("a1b2c3d")); // 7 chars
        assertFalse(AuthInputValidator.isValidPassword("A1"));
    }

    @Test
    public void authValidator_isValidPassword_requiresBothAsciiLetterAndDigit() {
        assertFalse(AuthInputValidator.isValidPassword("12345678"));
        assertFalse(AuthInputValidator.isValidPassword("abcdefgh"));
        assertFalse(AuthInputValidator.isValidPassword("ABCDEFGH"));
        assertFalse(AuthInputValidator.isValidPassword("!@#$%^&*()"));
        assertFalse(AuthInputValidator.isValidPassword("1234567đ")); // non-ASCII letter
    }

    @Test
    public void authValidator_isValidEmail_acceptsStandardEmails() {
        assertTrue(AuthInputValidator.isValidEmail("student@vsat.vn"));
        assertTrue(AuthInputValidator.isValidEmail("first.last+tag@sub.domain.edu.vn"));
        assertTrue(AuthInputValidator.isValidEmail("user_01-test%x@example.com"));
    }

    @Test
    public void authValidator_isValidEmail_rejectsMalformedAndOverlongEmails() {
        assertFalse(AuthInputValidator.isValidEmail(null));
        assertFalse(AuthInputValidator.isValidEmail(""));
        assertFalse(AuthInputValidator.isValidEmail("no-at-symbol.com"));
        assertFalse(AuthInputValidator.isValidEmail("@example.com"));
        assertFalse(AuthInputValidator.isValidEmail("user@localhost"));
        assertFalse(AuthInputValidator.isValidEmail("user@.com"));
        assertFalse(AuthInputValidator.isValidEmail("user@domain..com"));
        assertFalse(AuthInputValidator.isValidEmail("user name@example.com"));

        StringBuilder overlong = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            overlong.append('a');
        }
        overlong.append("@vsat.vn"); // 258 chars > MAX_EMAIL_LENGTH (255)
        assertFalse(AuthInputValidator.isValidEmail(overlong.toString()));
    }

    @Test
    public void authValidator_isValidOtpCode_requiresExactlySixDigits() {
        assertTrue(AuthInputValidator.isValidOtpCode("000000"));
        assertTrue(AuthInputValidator.isValidOtpCode("123456"));
        assertTrue(AuthInputValidator.isValidOtpCode("987654"));

        assertFalse(AuthInputValidator.isValidOtpCode(null));
        assertFalse(AuthInputValidator.isValidOtpCode(""));
        assertFalse(AuthInputValidator.isValidOtpCode("12345"));
        assertFalse(AuthInputValidator.isValidOtpCode("1234567"));
        assertFalse(AuthInputValidator.isValidOtpCode("12345a"));
        assertFalse(AuthInputValidator.isValidOtpCode(" 123456 "));
    }

    @Test
    public void authValidator_isValidFullName_enforcesMinTrimmedLength() {
        assertTrue(AuthInputValidator.isValidFullName("An"));
        assertTrue(AuthInputValidator.isValidFullName("  An  "));
        assertTrue(AuthInputValidator.isValidFullName("Nguyễn Văn A"));

        assertFalse(AuthInputValidator.isValidFullName(null));
        assertFalse(AuthInputValidator.isValidFullName(""));
        assertFalse(AuthInputValidator.isValidFullName("   "));
        assertFalse(AuthInputValidator.isValidFullName("A"));
        assertFalse(AuthInputValidator.isValidFullName(" A "));
    }

    @Test
    public void authValidator_isBlank_handlesNullWhitespaceAndText() {
        assertTrue(AuthInputValidator.isBlank(null));
        assertTrue(AuthInputValidator.isBlank(""));
        assertTrue(AuthInputValidator.isBlank(" \t\n "));
        assertFalse(AuthInputValidator.isBlank("x"));
    }

    // ─── GreetingFormatter ───────────────────────────────────────────────────

    @Test
    public void greetingFormatter_morningHoursBelowTwelve() {
        assertEquals("Chào buổi sáng", GreetingFormatter.timeOfDayPrefix(0));
        assertEquals("Chào buổi sáng", GreetingFormatter.timeOfDayPrefix(7));
        assertEquals("Chào buổi sáng", GreetingFormatter.timeOfDayPrefix(11));
    }

    @Test
    public void greetingFormatter_afternoonHoursTwelveToSeventeen() {
        assertEquals("Chào buổi chiều", GreetingFormatter.timeOfDayPrefix(12));
        assertEquals("Chào buổi chiều", GreetingFormatter.timeOfDayPrefix(15));
        assertEquals("Chào buổi chiều", GreetingFormatter.timeOfDayPrefix(17));
    }

    @Test
    public void greetingFormatter_eveningHoursEighteenAndAbove() {
        assertEquals("Chào buổi tối", GreetingFormatter.timeOfDayPrefix(18));
        assertEquals("Chào buổi tối", GreetingFormatter.timeOfDayPrefix(21));
        assertEquals("Chào buổi tối", GreetingFormatter.timeOfDayPrefix(23));
    }

    @Test
    public void greetingFormatter_buildGreeting_trimsNameAndAppliesFallbackChain() {
        assertEquals("Chào buổi sáng, Minh!",
                GreetingFormatter.buildTimeOfDayGreeting(9, "  Minh  "));
        assertEquals("Chào buổi chiều, bạn!",
                GreetingFormatter.buildTimeOfDayGreeting(14, null));
        assertEquals("Chào buổi tối, bạn!",
                GreetingFormatter.buildTimeOfDayGreeting(20, "   "));

        assertEquals("Chào buổi sáng, Quản trị viên!",
                GreetingFormatter.buildTimeOfDayGreeting(8, "  ", "  Quản trị viên  "));
        assertEquals("Chào buổi tối, bạn!",
                GreetingFormatter.buildTimeOfDayGreeting(19, null, "   "));
        assertEquals("Chào buổi chiều, bạn!",
                GreetingFormatter.buildTimeOfDayGreeting(13, "", null));
    }

    @Test
    public void greetingFormatter_buildCurrentGreeting_formatsValidGreeting() {
        String greeting = GreetingFormatter.buildCurrentGreeting("Lan", "bạn");
        assertTrue(greeting.startsWith("Chào buổi "));
        assertTrue(greeting.endsWith(", Lan!"));

        String fallbackGreeting = GreetingFormatter.buildCurrentGreeting("   ", "Admin");
        assertTrue(fallbackGreeting.endsWith(", Admin!"));
    }
}
