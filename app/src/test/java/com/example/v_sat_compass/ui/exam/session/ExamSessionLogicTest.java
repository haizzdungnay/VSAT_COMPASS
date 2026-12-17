package com.example.v_sat_compass.ui.exam.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.v_sat_compass.data.engine.AdmissionPredictorEngine;
import com.example.v_sat_compass.data.engine.AdmissionPredictorEngine.ScoreScale;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.session.QuestionAnswerKeyResponse;
import com.google.gson.Gson;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class ExamSessionLogicTest {

    @Test
    public void shortAnswerSyncHelper_tracksDirtyAndOnlyMarksNonEmptyAsAnswered() {
        ShortAnswerSyncHelper helper = new ShortAnswerSyncHelper();
        Map<Long, String> shortAnswers = new HashMap<>();
        Map<Long, Long> selectedAnswers = new HashMap<>();

        // Whitespace-only input must NOT mark selectedAnswers as answered
        String normalizedBlank = helper.onTextChanged(101L, "   ", shortAnswers, selectedAnswers);
        assertEquals("", normalizedBlank);
        assertFalse(shortAnswers.containsKey(101L));
        assertFalse(selectedAnswers.containsKey(101L));
        assertFalse(helper.isDirty(101L));

        // Typing a valid value marks both maps and flags dirty for flush
        String normalized = helper.onTextChanged(101L, " 42.5 ", shortAnswers, selectedAnswers);
        assertEquals("42.5", normalized);
        assertEquals("42.5", shortAnswers.get(101L));
        assertTrue(selectedAnswers.containsKey(101L));
        assertTrue(helper.isDirty(101L));
        assertTrue(helper.hasDirtyAnswers());

        Map<Long, String> dirty = helper.collectDirtyEntries(shortAnswers);
        assertEquals(1, dirty.size());
        assertEquals("42.5", dirty.get(101L));
        assertEquals("42.5", ShortAnswerSyncHelper.buildPayload(dirty.get(101L)).get("value"));

        // Marking synced clears dirty state
        helper.markSynced(101L, "42.5", shortAnswers);
        assertFalse(helper.isDirty(101L));
        assertFalse(helper.hasDirtyAnswers());

        // Clearing previously synced answer marks dirty so backend removes stale answer
        helper.onTextChanged(101L, "", shortAnswers, selectedAnswers);
        assertFalse(selectedAnswers.containsKey(101L));
        assertTrue(helper.isDirty(101L));
        assertNull(ShortAnswerSyncHelper.buildPayload(""));

        // Failed save can mark dirty again for retry on submit
        helper.markSynced(101L, "", shortAnswers);
        assertFalse(helper.isDirty(101L));
        helper.markDirty(101L);
        assertTrue(helper.isDirty(101L));
    }

    @Test
    public void shortAnswerSyncHelper_sanitizeRestoredState_dropsBlankEntries() {
        ShortAnswerSyncHelper helper = new ShortAnswerSyncHelper();
        Map<Long, String> shortAnswers = new HashMap<>();
        Map<Long, Long> selectedAnswers = new HashMap<>();
        shortAnswers.put(1L, "   ");
        shortAnswers.put(2L, " 99 ");
        selectedAnswers.put(1L, null);

        helper.sanitizeRestoredState(shortAnswers, selectedAnswers);

        assertFalse(shortAnswers.containsKey(1L));
        assertFalse(selectedAnswers.containsKey(1L));
        assertEquals("99", shortAnswers.get(2L));
        assertTrue(selectedAnswers.containsKey(2L));
    }

    @Test
    public void admissionPredictorScaleValidation_rejectsOutOfBoundsAndNeverSilentlyMultiplies450Mode() {
        // Valid low 3-subject score <= 150 MUST NOT be multiplied by 3 in 450-scale mode!
        assertEquals(120.0,
                AdmissionPredictorEngine.normalizeAndValidateScore(120.0, ScoreScale.TOTAL_THREE_SUBJECTS_450),
                0.0001);
        assertEquals(9.5,
                AdmissionPredictorEngine.normalizeAndValidateScore(9.5, ScoreScale.TOTAL_THREE_SUBJECTS_450),
                0.0001);
        assertEquals(0.0,
                AdmissionPredictorEngine.normalizeAndValidateScore(0.0, ScoreScale.TOTAL_THREE_SUBJECTS_450),
                0.0001);
        assertEquals(450.0,
                AdmissionPredictorEngine.normalizeAndValidateScore(450.0, ScoreScale.TOTAL_THREE_SUBJECTS_450),
                0.0001);

        // Single-subject 150-scale explicitly converts x3 to 450-scale
        assertEquals(315.0,
                AdmissionPredictorEngine.normalizeAndValidateScore(105.0, ScoreScale.SINGLE_SUBJECT_150),
                0.0001);
        assertEquals(450.0,
                AdmissionPredictorEngine.normalizeAndValidateScore(150.0, ScoreScale.SINGLE_SUBJECT_150),
                0.0001);

        // Negative scores rejected in both scales
        assertRejects(-1.0, ScoreScale.TOTAL_THREE_SUBJECTS_450);
        assertRejects(-0.5, ScoreScale.SINGLE_SUBJECT_150);

        // Over-limit scores rejected in respective scales
        assertRejects(450.1, ScoreScale.TOTAL_THREE_SUBJECTS_450);
        assertRejects(150.1, ScoreScale.SINGLE_SUBJECT_150);
        assertRejects(Double.NaN, ScoreScale.TOTAL_THREE_SUBJECTS_450);
    }

    @Test
    public void questionAnswerKey_fromLocalQuestion_extractsCorrectOptionsAndExplanation() {
        String json = "{"
                + "\"id\":501,"
                + "\"question_text\":\"2+2=?\","
                + "\"explanation\":\"2+2=4\","
                + "\"options\":["
                + "  {\"id\":5011,\"option_label\":\"A\",\"option_text\":\"3\",\"is_correct\":false},"
                + "  {\"id\":5012,\"option_label\":\"B\",\"option_text\":\"4\",\"is_correct\":true}"
                + "]}";
        Question q = new Gson().fromJson(json, Question.class);
        QuestionAnswerKeyResponse key = QuestionAnswerKeyResponse.fromLocalQuestion(q);

        assertNotNull(key);
        assertEquals(501L, key.getQuestionId());
        assertEquals(1, key.getCorrectOptionIds().size());
        assertEquals(Long.valueOf(5012L), key.getCorrectOptionIds().get(0));
        assertEquals("2+2=4", key.getExplanation());
    }

    private static void assertRejects(double rawScore, ScoreScale scale) {
        try {
            AdmissionPredictorEngine.normalizeAndValidateScore(rawScore, scale);
            fail("Expected IllegalArgumentException for rawScore=" + rawScore + " scale=" + scale);
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }
}
