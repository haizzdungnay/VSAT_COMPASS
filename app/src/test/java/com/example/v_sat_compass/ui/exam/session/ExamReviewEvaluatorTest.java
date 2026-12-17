package com.example.v_sat_compass.ui.exam.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class ExamReviewEvaluatorTest {

    // ─── matchesShortAnswer & normalizeShortAnswer ───────────────────────────

    @Test
    public void matchesShortAnswer_exactMatch_returnsTrue() {
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("42", "42"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("3.14", "3.14"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("H2O", "H2O"));
    }

    @Test
    public void matchesShortAnswer_commaAndDotDecimals_treatedEquivalently() {
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("3,14", "3.14"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("3.14", "3,14"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("-0,25", "-0.25"));
    }

    @Test
    public void matchesShortAnswer_collapsesInternalAndSurroundingWhitespace() {
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("   x   =   2   ", "x = 2"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("ha\t\tnoi", "ha noi"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer(" 12  cm ", "12 cm"));
    }

    @Test
    public void matchesShortAnswer_caseInsensitiveMatch() {
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("Ha Noi", "ha noi"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("CO2", "co2"));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("true", "TRUE"));
    }

    @Test
    public void matchesShortAnswer_multiAnswerPipeAndSemicolonDelimiters() {
        String official = "1/2 | 0.5 ; 0,50";
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("1/2", official));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("0,5", official));
        assertTrue(ExamReviewEvaluator.matchesShortAnswer("0.50", official));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("0.25", official));
    }

    @Test
    public void matchesShortAnswer_nullOrBlankInputs_returnsFalse() {
        assertFalse(ExamReviewEvaluator.matchesShortAnswer(null, "42"));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("42", null));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer(null, null));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("", "42"));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("   ", "   "));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("42", "   "));
    }

    @Test
    public void matchesShortAnswer_exactMismatch_returnsFalse() {
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("3.14", "3.15"));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("12", "120"));
        assertFalse(ExamReviewEvaluator.matchesShortAnswer("abc", "abcd"));
    }

    @Test
    public void normalizeShortAnswer_handlesNullWhitespaceCommaAndCase() {
        assertEquals("", ExamReviewEvaluator.normalizeShortAnswer(null));
        assertEquals("", ExamReviewEvaluator.normalizeShortAnswer("   \t "));
        assertEquals("1.5 m/s", ExamReviewEvaluator.normalizeShortAnswer("  1,5   M/S  "));
    }

    // ─── extractShortAnswer ──────────────────────────────────────────────────

    @Test
    public void extractShortAnswer_followsValueTextAnswerPriorityAndTrims() {
        assertNull(ExamReviewEvaluator.extractShortAnswer(null));
        assertNull(ExamReviewEvaluator.extractShortAnswer(Collections.emptyMap()));

        Map<String, Object> allThree = new HashMap<>();
        allThree.put("value", " 10.5 ");
        allThree.put("text", "20");
        allThree.put("answer", "30");
        assertEquals("10.5", ExamReviewEvaluator.extractShortAnswer(allThree));

        Map<String, Object> textAndAnswer = new HashMap<>();
        textAndAnswer.put("text", " 20 ");
        textAndAnswer.put("answer", "30");
        assertEquals("20", ExamReviewEvaluator.extractShortAnswer(textAndAnswer));

        Map<String, Object> answerOnly = new HashMap<>();
        answerOnly.put("answer", 42);
        assertEquals("42", ExamReviewEvaluator.extractShortAnswer(answerOnly));
    }

    // ─── extractBooleanChoice & lookupBoolean ────────────────────────────────

    @Test
    public void extractBooleanChoice_handlesBooleanValuesAndKeyFallbackOrder() {
        Map<String, Object> byLower = new HashMap<>();
        byLower.put("a", Boolean.TRUE);
        assertEquals(Boolean.TRUE, ExamReviewEvaluator.extractBooleanChoice(byLower, "a", "A"));

        Map<String, Object> byRaw = new HashMap<>();
        byRaw.put("PropA", Boolean.FALSE);
        assertEquals(Boolean.FALSE, ExamReviewEvaluator.extractBooleanChoice(byRaw, "propa", "PropA"));

        Map<String, Object> byUpper = new HashMap<>();
        byUpper.put("B", Boolean.TRUE);
        assertEquals(Boolean.TRUE, ExamReviewEvaluator.extractBooleanChoice(byUpper, "b", "b"));
    }

    @Test
    public void extractBooleanChoice_parsesStringTrueFalseOneZeroAndVietnamese() {
        assertEquals(Boolean.TRUE, ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("a", " true "), "a", "A"));
        assertEquals(Boolean.TRUE, ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("a", "1"), "a", "A"));
        assertEquals(Boolean.TRUE, ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("a", "Đúng"), "a", "A"));
        assertEquals(Boolean.TRUE, ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("a", "đúng"), "a", "A"));

        assertEquals(Boolean.FALSE, ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("b", "FALSE"), "b", "B"));
        assertEquals(Boolean.FALSE, ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("b", "0"), "b", "B"));
        assertEquals(Boolean.FALSE, ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("b", " Sai "), "b", "B"));
    }

    @Test
    public void extractBooleanChoice_returnsNullForNullPayloadMissingOrInvalidValue() {
        assertNull(ExamReviewEvaluator.extractBooleanChoice(null, "a", "A"));
        assertNull(ExamReviewEvaluator.extractBooleanChoice(Collections.emptyMap(), "a", null));
        assertNull(ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("a", "yes"), "a", "A"));
        assertNull(ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("a", "maybe"), "a", "A"));
        assertNull(ExamReviewEvaluator.extractBooleanChoice(
                Collections.singletonMap("a", 1), "a", "A"));
    }

    @Test
    public void lookupBoolean_checksKeyLowerRawLabelUppercaseAndMissing() {
        assertNull(ExamReviewEvaluator.lookupBoolean(null, "a", "A"));
        assertNull(ExamReviewEvaluator.lookupBoolean(Collections.emptyMap(), "a", "A"));

        Map<String, Boolean> map = new HashMap<>();
        map.put("a", Boolean.TRUE);
        map.put("B", Boolean.FALSE);
        map.put("ItemC", Boolean.TRUE);

        assertEquals(Boolean.TRUE, ExamReviewEvaluator.lookupBoolean(map, "a", "A"));
        assertEquals(Boolean.FALSE, ExamReviewEvaluator.lookupBoolean(map, "b", "b"));
        assertEquals(Boolean.TRUE, ExamReviewEvaluator.lookupBoolean(map, "itemc", "ItemC"));
        assertNull(ExamReviewEvaluator.lookupBoolean(map, "d", "d"));
        assertNull(ExamReviewEvaluator.lookupBoolean(map, "d", null));
    }

    // ─── extractStringChoice & lookupString ──────────────────────────────────

    @Test
    public void extractStringChoice_prefersItemKeyFallsBackToRawLabelAndTrims() {
        assertNull(ExamReviewEvaluator.extractStringChoice(null, "1", "1."));
        assertNull(ExamReviewEvaluator.extractStringChoice(Collections.emptyMap(), "1", null));

        Map<String, Object> payload = new HashMap<>();
        payload.put("1", "  A  ");
        payload.put("Item2", " B ");
        payload.put("3", 4);

        assertEquals("A", ExamReviewEvaluator.extractStringChoice(payload, "1", "Item1"));
        assertEquals("B", ExamReviewEvaluator.extractStringChoice(payload, "2", "Item2"));
        assertEquals("4", ExamReviewEvaluator.extractStringChoice(payload, "3", null));
        assertNull(ExamReviewEvaluator.extractStringChoice(payload, "9", "Item9"));
    }

    @Test
    public void lookupString_prefersItemKeyFallsBackToRawLabel() {
        assertNull(ExamReviewEvaluator.lookupString(null, "1", "Item1"));
        assertNull(ExamReviewEvaluator.lookupString(Collections.emptyMap(), "1", "Item1"));

        Map<String, String> map = new HashMap<>();
        map.put("1", "C");
        map.put("Item2", "D");

        assertEquals("C", ExamReviewEvaluator.lookupString(map, "1", "Item1"));
        assertEquals("D", ExamReviewEvaluator.lookupString(map, "2", "Item2"));
        assertNull(ExamReviewEvaluator.lookupString(map, "3", "Item3"));
        assertNull(ExamReviewEvaluator.lookupString(map, "3", null));
    }

    // ─── isQuestionAnswered & computeAnsweredQuestionIds ─────────────────────

    @Test
    public void isQuestionAnswered_singleChoice_requiresSelectedOptionInModel() {
        ExamQuestionModel model = new ExamQuestionModel(
                10L, "Q-01", ExamQuestionMapper.TYPE_SINGLE_CHOICE,
                "2+2=?", null, null, null, null,
                Arrays.asList(
                        new ExamQuestionModel.OptionItem(100L, "A", "3", null),
                        new ExamQuestionModel.OptionItem(101L, "B", "4", null)
                ),
                Collections.emptyList()
        );

        assertTrue(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_SINGLE_CHOICE, 101L, null, model));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_SINGLE_CHOICE, 999L, null, model));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_SINGLE_CHOICE, null, null, model));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_SINGLE_CHOICE, 101L, null, null));
    }

    @Test
    public void isQuestionAnswered_trueFalseMatchingAndShortAnswerFormats() {
        Map<String, Object> nonEmpty = Collections.singletonMap("a", true);
        Map<String, Object> empty = Collections.emptyMap();

        // TRUE_FALSE
        assertTrue(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_TRUE_FALSE, null, nonEmpty, null));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_TRUE_FALSE, 101L, empty, null));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_TRUE_FALSE, 101L, null, null));

        // MATCHING
        assertTrue(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_MATCHING, null, Collections.singletonMap("1", "A"), null));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_MATCHING, 101L, empty, null));

        // SHORT_ANSWER & FILL_IN_BLANK
        assertTrue(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_SHORT_ANSWER, null, Collections.singletonMap("value", " 5.5 "), null));
        assertTrue(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_FILL_IN_BLANK, null, Collections.singletonMap("text", "ok"), null));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_SHORT_ANSWER, null, Collections.singletonMap("value", "   "), null));
        assertFalse(ExamReviewEvaluator.isQuestionAnswered(
                ExamQuestionMapper.TYPE_SHORT_ANSWER, null, empty, null));
    }

    @Test
    public void computeAnsweredQuestionIds_unionsSelectedAndNonEmptyPayloads() {
        Map<Long, Long> selected = new HashMap<>();
        selected.put(1L, 100L);
        selected.put(2L, null); // unselected / null value should be ignored unless payload exists
        selected.put(null, 200L);

        Map<Long, Map<String, Object>> payloads = new HashMap<>();
        payloads.put(2L, Collections.singletonMap("value", "42"));
        payloads.put(3L, Collections.singletonMap("a", Boolean.TRUE));
        payloads.put(4L, Collections.emptyMap());
        payloads.put(5L, null);
        payloads.put(null, Collections.singletonMap("a", Boolean.FALSE));

        Set<Long> answered = ExamReviewEvaluator.computeAnsweredQuestionIds(selected, payloads);
        assertEquals(3, answered.size());
        assertTrue(answered.contains(1L));
        assertTrue(answered.contains(2L));
        assertTrue(answered.contains(3L));
        assertFalse(answered.contains(4L));
        assertFalse(answered.contains(5L));

        assertTrue(ExamReviewEvaluator.computeAnsweredQuestionIds(null, null).isEmpty());
    }
}
