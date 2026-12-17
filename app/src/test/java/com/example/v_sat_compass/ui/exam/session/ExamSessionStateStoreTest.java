package com.example.v_sat_compass.ui.exam.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.os.Bundle;

import com.example.v_sat_compass.data.model.ClientSubmitRequest;
import com.example.v_sat_compass.data.repository.OfflineExamSyncRepository;
import com.example.v_sat_compass.util.SharedGson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ExamSessionStateStoreTest {

    // ─── Question IDs & Answer Recording ─────────────────────────────────────

    @Test
    public void setQuestionIds_updatesListAndTotalQuestionsAndHandlesNull() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.setQuestionIds(Arrays.asList(10L, 20L, 30L));
        assertEquals(3, store.getTotalQuestions());
        assertEquals(Arrays.asList(10L, 20L, 30L), store.getQuestionIds());

        store.setQuestionIds(null);
        assertEquals(0, store.getTotalQuestions());
        assertTrue(store.getQuestionIds().isEmpty());
    }

    @Test
    public void selectSingleChoice_recordsOptionAndMarksQuestionAnswered() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.setQuestionIds(Collections.singletonList(101L));

        assertFalse(store.isQuestionAnswered(101L));
        store.selectSingleChoice(101L, 5001L);

        assertEquals(Long.valueOf(5001L), store.getSelectedAnswers().get(101L));
        assertTrue(store.isQuestionAnswered(101L));
        assertEquals(1, store.countAnswered());
    }

    @Test
    public void selectTrueFalse_accumulatesPropositionsAndReturnsDefensiveCopy() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        Map<String, Object> first = store.selectTrueFalse(201L, 7001L, "a", true);
        Map<String, Object> second = store.selectTrueFalse(201L, 7002L, "b", false);

        assertEquals(1, first.size());
        assertEquals(Boolean.TRUE, first.get("a"));

        assertEquals(2, second.size());
        assertEquals(Boolean.TRUE, second.get("a"));
        assertEquals(Boolean.FALSE, second.get("b"));
        assertEquals(Long.valueOf(7002L), store.getSelectedAnswers().get(201L));
        assertTrue(store.isQuestionAnswered(201L));

        // Mutating returned snapshot must NOT affect internal state
        second.put("c", true);
        assertFalse(store.getTrueFalseAnswers().get(201L).containsKey("c"));
    }

    @Test
    public void selectMatching_accumulatesPairsAndReturnsDefensiveCopy() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        Map<String, Object> first = store.selectMatching(301L, 8001L, "1", "C");
        Map<String, Object> second = store.selectMatching(301L, 8002L, "2", "A");

        assertEquals("C", first.get("1"));
        assertEquals(2, second.size());
        assertEquals("C", second.get("1"));
        assertEquals("A", second.get("2"));
        assertTrue(store.isQuestionAnswered(301L));

        // Mutating returned snapshot must NOT affect internal state
        second.put("3", "D");
        assertFalse(store.getMatchingAnswers().get(301L).containsKey("3"));
    }

    @Test
    public void shortAnswer_recordedAndClearedViaSyncHelperUpdatesAnsweredState() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        ShortAnswerSyncHelper syncHelper = new ShortAnswerSyncHelper();
        store.setQuestionIds(Collections.singletonList(401L));

        syncHelper.onTextChanged(401L, " 12.5 ", store.getShortAnswers(), store.getSelectedAnswers());
        assertTrue(store.isQuestionAnswered(401L));
        assertEquals(1, store.countAnswered());
        assertEquals("12.5", store.getShortAnswers().get(401L));

        syncHelper.onTextChanged(401L, "   ", store.getShortAnswers(), store.getSelectedAnswers());
        assertFalse(store.isQuestionAnswered(401L));
        assertEquals(0, store.countAnswered());
    }

    // ─── buildAnswerPayload & Priority ───────────────────────────────────────

    @Test
    public void buildAnswerPayload_withExplicitTypeSelectsRequestedStoreOnly() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.selectTrueFalse(1L, null, "a", true);
        store.selectMatching(1L, null, "1", "B");
        store.getShortAnswers().put(1L, "99");

        Map<String, Object> tf = store.buildAnswerPayload(1L, ExamQuestionMapper.TYPE_TRUE_FALSE);
        assertNotNull(tf);
        assertEquals(Boolean.TRUE, tf.get("a"));
        assertEquals(1, tf.size());

        Map<String, Object> match = store.buildAnswerPayload(1L, ExamQuestionMapper.TYPE_MATCHING);
        assertNotNull(match);
        assertEquals("B", match.get("1"));
        assertEquals(1, match.size());

        Map<String, Object> sa = store.buildAnswerPayload(1L, ExamQuestionMapper.TYPE_SHORT_ANSWER);
        assertNotNull(sa);
        assertEquals("99", sa.get("value"));

        Map<String, Object> fib = store.buildAnswerPayload(1L, ExamQuestionMapper.TYPE_FILL_IN_BLANK);
        assertNotNull(fib);
        assertEquals("99", fib.get("value"));

        assertNull(store.buildAnswerPayload(999L, ExamQuestionMapper.TYPE_TRUE_FALSE));
        assertNull(store.buildAnswerPayload(999L, ExamQuestionMapper.TYPE_MATCHING));
        assertNull(store.buildAnswerPayload(999L, ExamQuestionMapper.TYPE_SHORT_ANSWER));
    }

    @Test
    public void buildAnswerPayload_withoutTypeFollowsPriorityTrueFalseThenMatchingThenShortAnswer() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.getShortAnswers().put(10L, "42");
        assertEquals("42", store.buildAnswerPayload(10L).get("value"));

        // Adding matching overrides short answer in untyped priority
        store.selectMatching(10L, null, "1", "A");
        Map<String, Object> afterMatch = store.buildAnswerPayload(10L);
        assertNotNull(afterMatch);
        assertEquals("A", afterMatch.get("1"));
        assertNull(afterMatch.get("value"));

        // Adding true/false overrides matching in untyped priority
        store.selectTrueFalse(10L, null, "a", false);
        Map<String, Object> afterTf = store.buildAnswerPayload(10L);
        assertNotNull(afterTf);
        assertEquals(Boolean.FALSE, afterTf.get("a"));
        assertNull(afterTf.get("1"));

        assertNull(store.buildAnswerPayload(999L));
    }

    @Test
    public void buildSubmitAnswerBody_includesOptionalFieldsOnlyWhenPresent() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.toggleBookmark(50L);
        store.enterQuestion(50L, 1_000L);
        store.recordCurrentQuestionTime(6_500L); // 5 seconds

        Map<String, Object> payload = Collections.singletonMap("value", "3.14");
        Map<String, Object> full = store.buildSubmitAnswerBody(50L, 500L, payload);
        assertEquals(50L, full.get("questionId"));
        assertEquals(500L, full.get("selectedOptionId"));
        assertEquals(payload, full.get("answerPayload"));
        assertEquals(Boolean.TRUE, full.get("isBookmarked"));
        assertEquals(5, full.get("timeSpentSeconds"));

        Map<String, Object> minimal = store.buildSubmitAnswerBody(51L, null, Collections.emptyMap());
        assertEquals(51L, minimal.get("questionId"));
        assertFalse(minimal.containsKey("selectedOptionId"));
        assertFalse(minimal.containsKey("answerPayload"));
        assertEquals(Boolean.FALSE, minimal.get("isBookmarked"));
        assertEquals(0, minimal.get("timeSpentSeconds"));
    }

    // ─── Client Submit & Offline Sync Payloads ───────────────────────────────

    @Test
    public void buildClientSubmitAnswers_preservesOrderBookmarksAndAllFourFormatPayloads() {
        ExamSessionStateStore store = createPopulatedFourFormatStore();

        List<ClientSubmitRequest.AnswerItem> items = store.buildClientSubmitAnswers();
        assertEquals(4, items.size());

        JsonArray arr = JsonParser.parseString(SharedGson.get().toJson(items)).getAsJsonArray();
        // Q1: SINGLE_CHOICE (bookmarked)
        JsonObject q1 = arr.get(0).getAsJsonObject();
        assertEquals(1L, q1.get("questionId").getAsLong());
        assertEquals(101L, q1.get("selectedOptionId").getAsLong());
        assertEquals(1, q1.get("questionOrder").getAsInt());
        assertTrue(q1.get("bookmarked").getAsBoolean());
        assertFalse(q1.has("answerPayload"));

        // Q2: TRUE_FALSE
        JsonObject q2 = arr.get(1).getAsJsonObject();
        assertEquals(2L, q2.get("questionId").getAsLong());
        assertEquals(2, q2.get("questionOrder").getAsInt());
        assertFalse(q2.get("bookmarked").getAsBoolean());
        assertTrue(q2.getAsJsonObject("answerPayload").get("a").getAsBoolean());

        // Q3: MATCHING
        JsonObject q3 = arr.get(2).getAsJsonObject();
        assertEquals(3L, q3.get("questionId").getAsLong());
        assertEquals(3, q3.get("questionOrder").getAsInt());
        assertEquals("B", q3.getAsJsonObject("answerPayload").get("1").getAsString());

        // Q4: SHORT_ANSWER
        JsonObject q4 = arr.get(3).getAsJsonObject();
        assertEquals(4L, q4.get("questionId").getAsLong());
        assertEquals(4, q4.get("questionOrder").getAsInt());
        assertEquals("42.5", q4.getAsJsonObject("answerPayload").get("value").getAsString());
    }

    @Test
    public void buildOfflineSyncAnswers_preservesOrderBookmarksAndAllFourFormatPayloads() {
        ExamSessionStateStore store = createPopulatedFourFormatStore();

        List<OfflineExamSyncRepository.Answer> items = store.buildOfflineSyncAnswers();
        assertEquals(4, items.size());

        JsonArray arr = JsonParser.parseString(SharedGson.get().toJson(items)).getAsJsonArray();
        assertEquals(1L, arr.get(0).getAsJsonObject().get("questionId").getAsLong());
        assertEquals(101L, arr.get(0).getAsJsonObject().get("selectedOptionId").getAsLong());
        assertTrue(arr.get(0).getAsJsonObject().get("bookmarked").getAsBoolean());

        assertTrue(arr.get(1).getAsJsonObject().getAsJsonObject("answerPayload").get("a").getAsBoolean());
        assertEquals("B", arr.get(2).getAsJsonObject().getAsJsonObject("answerPayload").get("1").getAsString());
        assertEquals("42.5", arr.get(3).getAsJsonObject().getAsJsonObject("answerPayload").get("value").getAsString());
    }

    @Test
    public void buildJsonHelpers_serializeSelectedAndNonEmptyPayloadsOnly() {
        ExamSessionStateStore store = createPopulatedFourFormatStore();

        JsonObject selectedJson = JsonParser.parseString(store.buildSelectedAnswersJson()).getAsJsonObject();
        assertEquals(101L, selectedJson.get("1").getAsLong());

        JsonObject payloadsJson = JsonParser.parseString(store.buildAllAnswerPayloadsJson()).getAsJsonObject();
        assertFalse(payloadsJson.has("1")); // single choice has no answerPayload
        assertTrue(payloadsJson.has("2"));
        assertTrue(payloadsJson.has("3"));
        assertTrue(payloadsJson.has("4"));
        assertEquals("42.5", payloadsJson.getAsJsonObject("4").get("value").getAsString());
    }

    // ─── Counting, Bookmarks & Time Tracking ─────────────────────────────────

    @Test
    public void countAnswered_countsAllFourFormatsAndFallsBackWhenQuestionIdsEmpty() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.selectSingleChoice(1L, 10L);
        store.selectSingleChoice(2L, 20L);
        // Empty questionIds -> falls back to selectedAnswers.size()
        assertEquals(2, store.countAnswered());

        // With questionIds populated, counts across all 4 answer stores
        store.setQuestionIds(Arrays.asList(1L, 2L, 3L, 4L, 5L));
        store.getTrueFalseAnswers().put(3L, Collections.singletonMap("a", true));
        store.getMatchingAnswers().put(4L, Collections.singletonMap("1", "A"));
        store.getShortAnswers().put(5L, " 7 ");
        assertEquals(5, store.countAnswered());
    }

    @Test
    public void isQuestionAnswered_returnsFalseForBlankShortAnswerAndEmptyMaps() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.getShortAnswers().put(10L, "   ");
        store.getTrueFalseAnswers().put(11L, new HashMap<>());
        store.getMatchingAnswers().put(12L, new HashMap<>());

        assertFalse(store.isQuestionAnswered(10L));
        assertFalse(store.isQuestionAnswered(11L));
        assertFalse(store.isQuestionAnswered(12L));
        assertFalse(store.isQuestionAnswered(99L));
    }

    @Test
    public void toggleBookmark_flipsStateAndHandlesNullIdSafely() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        assertFalse(store.isBookmarked(null));
        assertFalse(store.isBookmarked(15L));

        assertTrue(store.toggleBookmark(15L));
        assertTrue(store.isBookmarked(15L));

        assertFalse(store.toggleBookmark(15L));
        assertFalse(store.isBookmarked(15L));
    }

    @Test
    public void enterQuestionAndRecordTime_accumulatesPerQuestionSecondsCorrectly() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        assertEquals(0, store.getQuestionTimeSpentSeconds(1L));

        // Spend 3.5s on Q1 -> records 3s when switching to Q2
        store.enterQuestion(1L, 10_000L);
        store.enterQuestion(2L, 13_500L);
        assertEquals(3, store.getQuestionTimeSpentSeconds(1L));
        assertEquals(0, store.getQuestionTimeSpentSeconds(2L));

        // Spend < 1s on Q2 -> ignored (0s added)
        store.recordCurrentQuestionTime(14_200L);
        assertEquals(0, store.getQuestionTimeSpentSeconds(2L));

        // Spend 5s total on Q2, then return to Q1 and spend 4s more -> Q1 totals 7s
        store.enterQuestion(1L, 18_500L);
        assertEquals(5, store.getQuestionTimeSpentSeconds(2L));

        store.recordCurrentQuestionTime(22_500L);
        assertEquals(7, store.getQuestionTimeSpentSeconds(1L));
    }

    @Test
    public void getElapsedSeconds_handlesUnstartedAndClampsNegativeDeltaToZero() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        assertEquals(0, store.getElapsedSeconds(50_000L));

        store.setSessionStartMillis(10_000L);
        assertEquals(0, store.getElapsedSeconds(5_000L));
        assertEquals(45, store.getElapsedSeconds(55_900L));
    }

    @Test
    public void saveAndRestoreFromBundle_roundTripsStateAndHandlesMalformedJson() {
        ExamSessionStateStore original = createPopulatedFourFormatStore();
        original.setSessionId(9876L);
        original.setVariantCode("VAR-A");
        original.setCurrentIndex(2);
        original.setHasRemoteSession(true);
        original.setOfflineDownloadedSession(true);
        original.setSessionStartMillis(100_000L);
        original.setRemainingTimeMillis(1_200_000L);
        original.enterQuestion(1L, 100_000L);
        original.recordCurrentQuestionTime(112_000L);
        // Include a whitespace short answer to verify sanitizeRestoredState cleans it
        original.getShortAnswers().put(99L, "   ");
        original.getSelectedAnswers().put(99L, null);

        Bundle bundle = createInMemoryBundle();
        original.saveToBundle(bundle);

        ExamSessionStateStore restored = new ExamSessionStateStore();
        ShortAnswerSyncHelper syncHelper = new ShortAnswerSyncHelper();
        assertTrue(restored.restoreFromBundle(bundle, 60, syncHelper));

        assertEquals(Long.valueOf(9876L), restored.getSessionId());
        assertEquals("VAR-A", restored.getVariantCode());
        assertEquals(2, restored.getCurrentIndex());
        assertTrue(restored.hasRemoteSession());
        assertTrue(restored.isOfflineDownloadedSession());
        assertEquals(100_000L, restored.getSessionStartMillis());
        assertEquals(1_200_000L, restored.getRemainingTimeMillis());
        assertEquals(Arrays.asList(1L, 2L, 3L, 4L), restored.getQuestionIds());
        assertEquals(Long.valueOf(101L), restored.getSelectedAnswers().get(1L));
        assertEquals(Boolean.TRUE, restored.getTrueFalseAnswers().get(2L).get("a"));
        assertEquals("B", restored.getMatchingAnswers().get(3L).get("1"));
        assertEquals("42.5", restored.getShortAnswers().get(4L));
        assertFalse(restored.getShortAnswers().containsKey(99L));
        assertFalse(restored.getSelectedAnswers().containsKey(99L));
        assertTrue(restored.isBookmarked(1L));
        assertEquals(12, restored.getQuestionTimeSpentSeconds(1L));

        // Empty bundle returns false
        assertFalse(new ExamSessionStateStore().restoreFromBundle(
                createInMemoryBundle(), 60, new ShortAnswerSyncHelper()));

        // Malformed JSON returns false without throwing
        Bundle broken = createInMemoryBundle();
        broken.putString("state_question_ids_json", "{not-a-json-array");
        assertFalse(new ExamSessionStateStore().restoreFromBundle(
                broken, 60, new ShortAnswerSyncHelper()));
    }

    private static ExamSessionStateStore createPopulatedFourFormatStore() {
        ExamSessionStateStore store = new ExamSessionStateStore();
        store.setQuestionIds(Arrays.asList(1L, 2L, 3L, 4L));
        store.selectSingleChoice(1L, 101L);
        store.toggleBookmark(1L);
        store.selectTrueFalse(2L, 201L, "a", true);
        store.selectMatching(3L, 301L, "1", "B");
        store.getShortAnswers().put(4L, "42.5");
        return store;
    }

    private static Bundle createInMemoryBundle() {
        Map<String, Object> backing = new HashMap<>();
        Bundle bundle = mock(Bundle.class);

        doAnswer(inv -> {
            backing.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(bundle).putLong(anyString(), anyLong());

        doAnswer(inv -> {
            backing.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(bundle).putInt(anyString(), anyInt());

        doAnswer(inv -> {
            backing.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(bundle).putBoolean(anyString(), anyBoolean());

        doAnswer(inv -> {
            backing.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(bundle).putString(anyString(), nullable(String.class));

        when(bundle.getLong(anyString(), anyLong())).thenAnswer(inv -> {
            Object val = backing.get(inv.getArgument(0));
            return val instanceof Long ? val : inv.getArgument(1);
        });
        when(bundle.getInt(anyString(), anyInt())).thenAnswer(inv -> {
            Object val = backing.get(inv.getArgument(0));
            return val instanceof Integer ? val : inv.getArgument(1);
        });
        when(bundle.getBoolean(anyString(), anyBoolean())).thenAnswer(inv -> {
            Object val = backing.get(inv.getArgument(0));
            return val instanceof Boolean ? val : inv.getArgument(1);
        });
        when(bundle.getString(anyString())).thenAnswer(inv -> {
            Object val = backing.get(inv.getArgument(0));
            return val instanceof String ? val : null;
        });

        return bundle;
    }
}
