package com.example.v_sat_compass.ui.admin.questions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.ui.admin.questions.ReviewCommentValidator.ErrorCode;

import org.junit.Test;

import java.util.Arrays;

public class ReviewCommentValidatorTest {

    @Test
    public void validate_requiredTrue_rejectsNullEmptyAndWhitespace() {
        assertEquals(ErrorCode.REQUIRED, ReviewCommentValidator.validate(null, true));
        assertEquals(ErrorCode.REQUIRED, ReviewCommentValidator.validate("", true));
        assertEquals(ErrorCode.REQUIRED, ReviewCommentValidator.validate("   \t\n  ", true));
    }

    @Test
    public void validate_requiredFalse_acceptsNullEmptyAndWhitespace() {
        assertEquals(ErrorCode.NONE, ReviewCommentValidator.validate(null, false));
        assertEquals(ErrorCode.NONE, ReviewCommentValidator.validate("", false));
        assertEquals(ErrorCode.NONE, ReviewCommentValidator.validate("   ", false));
    }

    @Test
    public void validate_acceptsValidCommentsForBothRequiredAndOptional() {
        assertEquals(ErrorCode.NONE, ReviewCommentValidator.validate("Cần bổ sung giải thích chi tiết", true));
        assertEquals(ErrorCode.NONE, ReviewCommentValidator.validate("OK", false));
    }

    @Test
    public void validate_exact2000CharacterBoundary_passes() {
        String exactly2000 = repeat('a', 2000);
        assertEquals(ErrorCode.NONE, ReviewCommentValidator.validate(exactly2000, true));
        assertEquals(ErrorCode.NONE, ReviewCommentValidator.validate(exactly2000, false));
    }

    @Test
    public void validate_2001Characters_failsWithTooLong() {
        String length2001 = repeat('a', 2001);
        assertEquals(ErrorCode.TOO_LONG, ReviewCommentValidator.validate(length2001, true));
        assertEquals(ErrorCode.TOO_LONG, ReviewCommentValidator.validate(length2001, false));
    }

    @Test
    public void validate_over2000WhitespaceChars_checksRequiredBeforeLength() {
        String spaces2001 = repeat(' ', 2001);
        assertEquals(ErrorCode.REQUIRED, ReviewCommentValidator.validate(spaces2001, true));
        assertEquals(ErrorCode.TOO_LONG, ReviewCommentValidator.validate(spaces2001, false));
    }

    @Test
    public void errorMessageVi_returnsExpectedLocalizedStrings() {
        assertEquals("Vui lòng nhập bình luận",
                ReviewCommentValidator.errorMessageVi(ErrorCode.REQUIRED));

        String tooLongMsg = ReviewCommentValidator.errorMessageVi(ErrorCode.TOO_LONG);
        assertNotNull(tooLongMsg);
        assertTrue(tooLongMsg.contains("2000"));
        assertEquals("Bình luận tối đa 2000 ký tự", tooLongMsg);

        assertNull(ReviewCommentValidator.errorMessageVi(ErrorCode.NONE));
    }

    @Test
    public void normalize_trimsWhitespaceAndHandlesNull() {
        assertEquals("", ReviewCommentValidator.normalize(null));
        assertEquals("", ReviewCommentValidator.normalize("   "));
        assertEquals("Đề đạt chuẩn", ReviewCommentValidator.normalize("  Đề đạt chuẩn \n "));
    }

    @Test
    public void maxCommentLength_matchesAdminReviewViewModelConstant() {
        assertEquals(2000, ReviewCommentValidator.MAX_COMMENT_LENGTH);
        assertEquals(AdminReviewViewModel.MAX_COMMENT_LENGTH, ReviewCommentValidator.MAX_COMMENT_LENGTH);
    }

    private static String repeat(char ch, int count) {
        char[] arr = new char[count];
        Arrays.fill(arr, ch);
        return new String(arr);
    }
}
