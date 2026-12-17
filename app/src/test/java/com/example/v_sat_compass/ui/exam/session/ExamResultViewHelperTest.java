package com.example.v_sat_compass.ui.exam.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ExamResultViewHelperTest {

    @Test
    public void formatResultPolicyNotice_manual_scoreNotReleased() {
        String notice = ExamResultViewHelper.formatResultPolicyNotice("MANUAL", null, false);
        assertEquals(
                "Ca thi này áp dụng chế độ công bố thủ công. Vui lòng đợi giáo viên mở kết quả rồi bấm Kiểm tra lại.",
                notice
        );
    }

    @Test
    public void formatResultPolicyNotice_manual_scoreAlreadyReleased() {
        String notice = ExamResultViewHelper.formatResultPolicyNotice("MANUAL", null, true);
        assertEquals(
                "Giáo viên đã công bố điểm; đáp án chi tiết sẽ mở sau khi giáo viên cho phép.",
                notice
        );
    }

    @Test
    public void formatResultPolicyNotice_manual_isCaseInsensitive() {
        assertEquals(
                ExamResultViewHelper.formatResultPolicyNotice("MANUAL", null, false),
                ExamResultViewHelper.formatResultPolicyNotice("manual", null, false)
        );
        assertEquals(
                ExamResultViewHelper.formatResultPolicyNotice("MANUAL", null, true),
                ExamResultViewHelper.formatResultPolicyNotice("Manual", null, true)
        );
    }

    @Test
    public void formatResultPolicyNotice_manualIgnoresAvailableAt() {
        String notice = ExamResultViewHelper.formatResultPolicyNotice(
                "MANUAL", "2026-06-01 18:00", false);
        assertFalse(notice.contains("2026-06-01"));
        assertTrue(notice.contains("công bố thủ công"));
    }

    @Test
    public void formatResultPolicyNotice_afterWindow_scoreNotReleasedWithAvailableAt() {
        String notice = ExamResultViewHelper.formatResultPolicyNotice(
                "AFTER_WINDOW", "  2026-06-01 18:00  ", false);
        assertEquals(
                "Điểm số và đáp án được giữ kín đến khi kết thúc khung giờ thi. Thời gian dự kiến: 2026-06-01 18:00.",
                notice
        );
    }

    @Test
    public void formatResultPolicyNotice_afterWindow_scoreAlreadyReleasedWithAvailableAt() {
        String notice = ExamResultViewHelper.formatResultPolicyNotice(
                "AFTER_WINDOW", "2026-06-01 18:00", true);
        assertEquals(
                "Bạn đã có điểm số; đáp án chi tiết chưa mở trong khung giờ thi. Thời gian dự kiến: 2026-06-01 18:00.",
                notice
        );
    }

    @Test
    public void formatResultPolicyNotice_afterWindow_withoutAvailableAtUsesAutoReleaseSuffix() {
        String expectedUnreleased =
                "Điểm số và đáp án được giữ kín đến khi kết thúc khung giờ thi. Kết quả sẽ tự động mở sau khi ca thi kết thúc.";
        assertEquals(expectedUnreleased,
                ExamResultViewHelper.formatResultPolicyNotice("AFTER_WINDOW", null, false));
        assertEquals(expectedUnreleased,
                ExamResultViewHelper.formatResultPolicyNotice("AFTER_WINDOW", "   ", false));

        String expectedReleased =
                "Bạn đã có điểm số; đáp án chi tiết chưa mở trong khung giờ thi. Kết quả sẽ tự động mở sau khi ca thi kết thúc.";
        assertEquals(expectedReleased,
                ExamResultViewHelper.formatResultPolicyNotice("AFTER_WINDOW", "", true));
    }

    @Test
    public void formatResultPolicyNotice_nullOrImmediatePolicy_usesWindowDefaultNotice() {
        String nullPolicyUnreleased =
                ExamResultViewHelper.formatResultPolicyNotice(null, null, false);
        String immediateUnreleased =
                ExamResultViewHelper.formatResultPolicyNotice("IMMEDIATE", null, false);
        assertEquals(nullPolicyUnreleased, immediateUnreleased);
        assertTrue(immediateUnreleased.contains("giữ kín"));
        assertTrue(immediateUnreleased.contains("tự động mở"));

        String immediateReleased =
                ExamResultViewHelper.formatResultPolicyNotice("IMMEDIATE", "2026-06-01 20:00", true);
        assertTrue(immediateReleased.contains("Bạn đã có điểm số"));
        assertTrue(immediateReleased.contains("Thời gian dự kiến: 2026-06-01 20:00."));
    }
}
