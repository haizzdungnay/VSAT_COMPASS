package com.example.v_sat_compass.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.widget.TextView;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.model.enums.QuestionStatus;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.enums.ReviewAction;

import org.junit.Test;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class QuestionEnumFormatterTest {

    // ─── QuestionType (regression guard for MATCHING & SHORT_ANSWER drift) ──

    @Test
    public void questionTypeLabel_coversAllEnumValuesIncludingMatchingAndShortAnswer() {
        Set<String> seen = new HashSet<>();
        for (QuestionType type : QuestionType.values()) {
            String label = QuestionEnumFormatter.questionTypeLabel(type);
            assertFalse("Blank label for " + type, label.isEmpty());
            assertTrue("Duplicate label for " + type + ": " + label, seen.add(label));
        }

        assertEquals("1 đáp án", QuestionEnumFormatter.questionTypeLabel(QuestionType.SINGLE_CHOICE));
        assertEquals("Nhiều đáp án", QuestionEnumFormatter.questionTypeLabel(QuestionType.MULTIPLE_CHOICE));
        assertEquals("Đúng / Sai", QuestionEnumFormatter.questionTypeLabel(QuestionType.TRUE_FALSE));
        assertEquals("Ghép hợp", QuestionEnumFormatter.questionTypeLabel(QuestionType.MATCHING));
        assertEquals("Trả lời ngắn", QuestionEnumFormatter.questionTypeLabel(QuestionType.SHORT_ANSWER));
        assertEquals("Điền khuyết", QuestionEnumFormatter.questionTypeLabel(QuestionType.FILL_IN_BLANK));
    }

    @Test
    public void questionTypeLabelRes_coversAllEnumValuesWithUniqueNonZeroIds() {
        Set<Integer> seenRes = new HashSet<>();
        for (QuestionType type : QuestionType.values()) {
            int res = QuestionEnumFormatter.questionTypeLabelRes(type);
            assertNotEquals("Missing string res for " + type, 0, res);
            assertTrue("Duplicate string res for " + type, seenRes.add(res));
        }

        assertEquals(R.string.cq_type_single_choice,
                QuestionEnumFormatter.questionTypeLabelRes(QuestionType.SINGLE_CHOICE));
        assertEquals(R.string.cq_type_multiple_choice,
                QuestionEnumFormatter.questionTypeLabelRes(QuestionType.MULTIPLE_CHOICE));
        assertEquals(R.string.cq_type_true_false,
                QuestionEnumFormatter.questionTypeLabelRes(QuestionType.TRUE_FALSE));
        assertEquals(R.string.cq_type_matching,
                QuestionEnumFormatter.questionTypeLabelRes(QuestionType.MATCHING));
        assertEquals(R.string.cq_type_short_answer,
                QuestionEnumFormatter.questionTypeLabelRes(QuestionType.SHORT_ANSWER));
        assertEquals(R.string.cq_type_fill_in_blank,
                QuestionEnumFormatter.questionTypeLabelRes(QuestionType.FILL_IN_BLANK));
    }

    @Test
    public void questionType_nullReturnsEmptyAndZero() {
        assertEquals(0, QuestionEnumFormatter.questionTypeLabelRes(null));
        assertEquals("", QuestionEnumFormatter.questionTypeLabel(null));
    }

    // ─── Difficulty ──────────────────────────────────────────────────────────

    @Test
    public void difficulty_coversAllEnumValuesForLabelResColorResAndText() {
        Set<Integer> labelResIds = new HashSet<>();
        Set<Integer> colorResIds = new HashSet<>();
        for (Difficulty difficulty : Difficulty.values()) {
            int labelRes = QuestionEnumFormatter.difficultyLabelRes(difficulty);
            int colorRes = QuestionEnumFormatter.difficultyColorRes(difficulty);
            String label = QuestionEnumFormatter.difficultyLabel(difficulty);

            assertNotEquals("Missing labelRes for " + difficulty, 0, labelRes);
            assertNotEquals("Fallback color for " + difficulty, R.color.text_secondary, colorRes);
            assertFalse("Blank label for " + difficulty, label.isEmpty());
            assertTrue(labelResIds.add(labelRes));
            assertTrue(colorResIds.add(colorRes));
        }

        assertEquals(R.string.cq_difficulty_easy, QuestionEnumFormatter.difficultyLabelRes(Difficulty.EASY));
        assertEquals(R.string.cq_difficulty_medium, QuestionEnumFormatter.difficultyLabelRes(Difficulty.MEDIUM));
        assertEquals(R.string.cq_difficulty_hard, QuestionEnumFormatter.difficultyLabelRes(Difficulty.HARD));
        assertEquals(R.string.cq_difficulty_very_hard, QuestionEnumFormatter.difficultyLabelRes(Difficulty.VERY_HARD));

        assertEquals(R.color.cq_difficulty_easy_bg, QuestionEnumFormatter.difficultyColorRes(Difficulty.EASY));
        assertEquals(R.color.cq_difficulty_medium_bg, QuestionEnumFormatter.difficultyColorRes(Difficulty.MEDIUM));
        assertEquals(R.color.cq_difficulty_hard_bg, QuestionEnumFormatter.difficultyColorRes(Difficulty.HARD));
        assertEquals(R.color.cq_difficulty_very_hard_bg, QuestionEnumFormatter.difficultyColorRes(Difficulty.VERY_HARD));

        assertEquals("Dễ", QuestionEnumFormatter.difficultyLabel(Difficulty.EASY));
        assertEquals("Trung bình", QuestionEnumFormatter.difficultyLabel(Difficulty.MEDIUM));
        assertEquals("Khó", QuestionEnumFormatter.difficultyLabel(Difficulty.HARD));
        assertEquals("Rất khó", QuestionEnumFormatter.difficultyLabel(Difficulty.VERY_HARD));
    }

    @Test
    public void difficulty_nullReturnsSafeDefaults() {
        assertEquals(0, QuestionEnumFormatter.difficultyLabelRes(null));
        assertEquals(R.color.text_secondary, QuestionEnumFormatter.difficultyColorRes(null));
        assertEquals("", QuestionEnumFormatter.difficultyLabel(null));
    }

    // ─── QuestionStatus ──────────────────────────────────────────────────────

    @Test
    public void questionStatus_coversAllEnumValuesForLabelResColorResAndText() {
        Set<Integer> labelResIds = new HashSet<>();
        Set<Integer> colorResIds = new HashSet<>();
        for (QuestionStatus status : QuestionStatus.values()) {
            int labelRes = QuestionEnumFormatter.statusLabelRes(status);
            int colorRes = QuestionEnumFormatter.statusColorRes(status);
            String label = QuestionEnumFormatter.statusLabel(status);

            assertNotEquals("Missing labelRes for " + status, 0, labelRes);
            assertNotEquals("Fallback color for " + status, R.color.text_secondary, colorRes);
            assertFalse("Blank label for " + status, label.isEmpty());
            assertTrue(labelResIds.add(labelRes));
            assertTrue(colorResIds.add(colorRes));
        }

        assertEquals(R.string.cq_status_draft, QuestionEnumFormatter.statusLabelRes(QuestionStatus.DRAFT));
        assertEquals(R.string.cq_status_pending_review, QuestionEnumFormatter.statusLabelRes(QuestionStatus.PENDING_REVIEW));
        assertEquals(R.string.cq_status_needs_revision, QuestionEnumFormatter.statusLabelRes(QuestionStatus.NEEDS_REVISION));
        assertEquals(R.string.cq_status_approved, QuestionEnumFormatter.statusLabelRes(QuestionStatus.APPROVED));
        assertEquals(R.string.cq_status_published, QuestionEnumFormatter.statusLabelRes(QuestionStatus.PUBLISHED));
        assertEquals(R.string.cq_status_hidden, QuestionEnumFormatter.statusLabelRes(QuestionStatus.HIDDEN));
        assertEquals(R.string.cq_status_archived, QuestionEnumFormatter.statusLabelRes(QuestionStatus.ARCHIVED));

        assertEquals("Nháp", QuestionEnumFormatter.statusLabel(QuestionStatus.DRAFT));
        assertEquals("Đang chờ duyệt", QuestionEnumFormatter.statusLabel(QuestionStatus.PENDING_REVIEW));
        assertEquals("Cần sửa", QuestionEnumFormatter.statusLabel(QuestionStatus.NEEDS_REVISION));
        assertEquals("Đã duyệt", QuestionEnumFormatter.statusLabel(QuestionStatus.APPROVED));
        assertEquals("Đã xuất bản", QuestionEnumFormatter.statusLabel(QuestionStatus.PUBLISHED));
        assertEquals("Đã ẩn", QuestionEnumFormatter.statusLabel(QuestionStatus.HIDDEN));
        assertEquals("Đã lưu trữ", QuestionEnumFormatter.statusLabel(QuestionStatus.ARCHIVED));
    }

    @Test
    public void questionStatus_nullReturnsSafeDefaults() {
        assertEquals(0, QuestionEnumFormatter.statusLabelRes(null));
        assertEquals(R.color.text_secondary, QuestionEnumFormatter.statusColorRes(null));
        assertEquals("", QuestionEnumFormatter.statusLabel(null));
    }

    // ─── ReviewAction ────────────────────────────────────────────────────────

    @Test
    public void reviewAction_coversAllEnumValuesForLabelResColorResAndText() {
        for (ReviewAction action : ReviewAction.values()) {
            assertNotEquals(0, QuestionEnumFormatter.reviewActionLabelRes(action));
            assertNotEquals(R.color.text_secondary, QuestionEnumFormatter.reviewActionColorRes(action));
            assertFalse(QuestionEnumFormatter.reviewActionLabel(action).isEmpty());
        }

        assertEquals(R.string.cqd_review_action_approve,
                QuestionEnumFormatter.reviewActionLabelRes(ReviewAction.APPROVE));
        assertEquals(R.string.cqd_review_action_request_revision,
                QuestionEnumFormatter.reviewActionLabelRes(ReviewAction.REQUEST_REVISION));
        assertEquals(R.string.cqd_review_action_reject,
                QuestionEnumFormatter.reviewActionLabelRes(ReviewAction.REJECT));

        assertEquals(R.color.success, QuestionEnumFormatter.reviewActionColorRes(ReviewAction.APPROVE));
        assertEquals(R.color.warning, QuestionEnumFormatter.reviewActionColorRes(ReviewAction.REQUEST_REVISION));
        assertEquals(R.color.error, QuestionEnumFormatter.reviewActionColorRes(ReviewAction.REJECT));

        assertEquals("Đã duyệt", QuestionEnumFormatter.reviewActionLabel(ReviewAction.APPROVE));
        assertEquals("Yêu cầu sửa", QuestionEnumFormatter.reviewActionLabel(ReviewAction.REQUEST_REVISION));
        assertEquals("Đã từ chối", QuestionEnumFormatter.reviewActionLabel(ReviewAction.REJECT));
    }

    @Test
    public void reviewAction_nullReturnsSafeDefaults() {
        assertEquals(0, QuestionEnumFormatter.reviewActionLabelRes(null));
        assertEquals(R.color.text_secondary, QuestionEnumFormatter.reviewActionColorRes(null));
        assertEquals("", QuestionEnumFormatter.reviewActionLabel(null));
    }

    // ─── examStatusLabel ─────────────────────────────────────────────────────

    @Test
    public void examStatusLabel_mapsAllKnownStatuses() {
        assertEquals("Đã xuất bản", QuestionEnumFormatter.examStatusLabel("PUBLISHED"));
        assertEquals("Bản nháp", QuestionEnumFormatter.examStatusLabel("DRAFT"));
        assertEquals("Chờ duyệt", QuestionEnumFormatter.examStatusLabel("PENDING_REVIEW"));
        assertEquals("Cần sửa", QuestionEnumFormatter.examStatusLabel("NEEDS_REVISION"));
        assertEquals("Đã duyệt", QuestionEnumFormatter.examStatusLabel("APPROVED"));
        assertEquals("Lưu trữ", QuestionEnumFormatter.examStatusLabel("ARCHIVED"));
        assertEquals("Đang ẩn", QuestionEnumFormatter.examStatusLabel("HIDDEN"));
    }

    @Test
    public void examStatusLabel_isCaseInsensitiveTrimmedAndTurkishLocaleSafe() {
        Locale original = Locale.getDefault();
        try {
            // In Turkish locale, "hidden".toUpperCase() without Locale.ROOT yields "HİDDEN"
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("Đang ẩn", QuestionEnumFormatter.examStatusLabel("hidden"));
            assertEquals("Đã xuất bản", QuestionEnumFormatter.examStatusLabel("  published  "));
            assertEquals("Chờ duyệt", QuestionEnumFormatter.examStatusLabel(" pending_review "));
            assertEquals("Cần sửa", QuestionEnumFormatter.examStatusLabel("Needs_Revision"));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    public void examStatusLabel_nullReturnsEmptyAndUnknownPreserved() {
        assertEquals("", QuestionEnumFormatter.examStatusLabel(null));
        assertEquals("CUSTOM_STATUS", QuestionEnumFormatter.examStatusLabel("CUSTOM_STATUS"));
        assertEquals("", QuestionEnumFormatter.examStatusLabel(""));
    }

    // ─── bindEnumLabel ───────────────────────────────────────────────────────

    @Test
    public void bindEnumLabel_setsLocalizedStringWhenResNonZero() {
        Context context = mock(Context.class);
        TextView textView = mock(TextView.class);
        when(textView.getContext()).thenReturn(context);
        when(context.getString(R.string.cq_type_matching)).thenReturn("Ghép hợp");

        QuestionEnumFormatter.bindEnumLabel(
                textView, R.string.cq_type_matching, QuestionType.MATCHING);

        verify(textView).setText("Ghép hợp");
    }

    @Test
    public void bindEnumLabel_fallsBackToEnumNameOrEmptyAndIgnoresNullView() {
        QuestionEnumFormatter.bindEnumLabel(null, R.string.cq_type_matching, QuestionType.MATCHING);

        TextView tvWithFallback = mock(TextView.class);
        QuestionEnumFormatter.bindEnumLabel(tvWithFallback, 0, QuestionType.SHORT_ANSWER);
        verify(tvWithFallback).setText("SHORT_ANSWER");

        TextView tvNoFallback = mock(TextView.class);
        QuestionEnumFormatter.bindEnumLabel(tvNoFallback, 0, null);
        verify(tvNoFallback).setText("");
    }
}
