package com.example.v_sat_compass.ui.exam.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.util.AudioPlayLimiter;
import com.example.v_sat_compass.util.SharedGson;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ExamQuestionMapperTest {

    // ─── resolveQuestionType & isShortAnswerType ─────────────────────────────

    @Test
    public void resolveQuestionType_explicitTypeTrimmedUppercasedAndOverridesCode() {
        assertEquals("TRUE_FALSE",
                ExamQuestionMapper.resolveQuestionType(" true_false ", "MATH-SA-01"));
        assertEquals("MATCHING",
                ExamQuestionMapper.resolveQuestionType("matching", "Q-TF-02"));
        assertEquals("SHORT_ANSWER",
                ExamQuestionMapper.resolveQuestionType("SHORT_ANSWER", "Q-MCQ-01"));
    }

    @Test
    public void resolveQuestionType_codeHeuristicTrueFalse() {
        assertEquals(ExamQuestionMapper.TYPE_TRUE_FALSE,
                ExamQuestionMapper.resolveQuestionType(null, "MATH-TF-01"));
        assertEquals(ExamQuestionMapper.TYPE_TRUE_FALSE,
                ExamQuestionMapper.resolveQuestionType("   ", "phys_true_false_02"));
    }

    @Test
    public void resolveQuestionType_codeHeuristicMatching() {
        assertEquals(ExamQuestionMapper.TYPE_MATCHING,
                ExamQuestionMapper.resolveQuestionType(null, "ENG-MATCH-03"));
        assertEquals(ExamQuestionMapper.TYPE_MATCHING,
                ExamQuestionMapper.resolveQuestionType("", "chem_match_01"));
    }

    @Test
    public void resolveQuestionType_codeHeuristicShortAnswer() {
        assertEquals(ExamQuestionMapper.TYPE_SHORT_ANSWER,
                ExamQuestionMapper.resolveQuestionType(null, "MATH-SA-05"));
        assertEquals(ExamQuestionMapper.TYPE_SHORT_ANSWER,
                ExamQuestionMapper.resolveQuestionType(" ", "bio_short_04"));
    }

    @Test
    public void resolveQuestionType_defaultsToSingleChoiceWhenUnmatchedOrNull() {
        assertEquals(ExamQuestionMapper.TYPE_SINGLE_CHOICE,
                ExamQuestionMapper.resolveQuestionType(null, null));
        assertEquals(ExamQuestionMapper.TYPE_SINGLE_CHOICE,
                ExamQuestionMapper.resolveQuestionType("  ", "  "));
        assertEquals(ExamQuestionMapper.TYPE_SINGLE_CHOICE,
                ExamQuestionMapper.resolveQuestionType(null, "Q-MCQ-10"));
    }

    @Test
    public void isShortAnswerType_matchesShortAnswerAndFillInBlankCaseInsensitively() {
        assertTrue(ExamQuestionMapper.isShortAnswerType("SHORT_ANSWER"));
        assertTrue(ExamQuestionMapper.isShortAnswerType("short_answer"));
        assertTrue(ExamQuestionMapper.isShortAnswerType("FILL_IN_BLANK"));
        assertTrue(ExamQuestionMapper.isShortAnswerType("fill_in_blank"));
        assertFalse(ExamQuestionMapper.isShortAnswerType("SINGLE_CHOICE"));
        assertFalse(ExamQuestionMapper.isShortAnswerType("MATCHING"));
        assertFalse(ExamQuestionMapper.isShortAnswerType(null));
    }

    @Test
    public void defaultOptionLabel_formatsByQuestionType() {
        assertEquals("a", ExamQuestionMapper.defaultOptionLabel(ExamQuestionMapper.TYPE_TRUE_FALSE, 0));
        assertEquals("d", ExamQuestionMapper.defaultOptionLabel("true_false", 3));

        assertEquals("1", ExamQuestionMapper.defaultOptionLabel(ExamQuestionMapper.TYPE_MATCHING, 0));
        assertEquals("4", ExamQuestionMapper.defaultOptionLabel("matching", 3));

        assertEquals("A", ExamQuestionMapper.defaultOptionLabel(ExamQuestionMapper.TYPE_SINGLE_CHOICE, 0));
        assertEquals("D", ExamQuestionMapper.defaultOptionLabel(null, 3));
    }

    // ─── fromQuestion ────────────────────────────────────────────────────────

    @Test
    public void fromQuestion_nullReturnsNull() {
        assertNull(ExamQuestionMapper.fromQuestion(null));
    }

    @Test
    public void fromQuestion_mapsPassageAudioOptionsAndMatchingChoices() {
        QuestionGroup group = new QuestionGroup(
                77L, "GRP-01", "Listening Part 1", "Read the dialogue carefully.",
                "https://cdn.vsat.vn/audio/part1.mp3", 120, 3
        );
        group.setImageUrl("https://cdn.vsat.vn/img/passage.png");
        group.setAudioProtected(Boolean.TRUE);

        Question.Option opt1 = new Question.Option();
        opt1.setId(501L);
        opt1.setOptionLabel(" 1 ");
        opt1.setOptionText("Capital of Vietnam");
        opt1.setImageUrl("https://cdn.vsat.vn/img/opt1.png");

        Question.Option opt2 = new Question.Option();
        opt2.setId(502L);
        opt2.setOptionLabel("   "); // blank -> fallback label "2" for MATCHING
        opt2.setOptionText("Capital of France");

        Question question = new Question();
        question.setId(900L);
        question.setQuestionCode("GEO-MATCH-01");
        question.setQuestionType(null); // resolved via code heuristic -> MATCHING
        question.setQuestionText("Match each country with its capital");
        question.setImageUrl("https://cdn.vsat.vn/img/q.png");
        question.setExplanation("Hanoi is in Vietnam, Paris is in France");
        question.setQuestionGroupId(70L);
        question.setQuestionGroup(group);
        question.setOptions(Arrays.asList(opt1, null, opt2));
        question.setMatchingChoices(Arrays.asList(
                new Question.MatchingChoice("A", "Hanoi"),
                null,
                new Question.MatchingChoice("B", "Paris")
        ));

        ExamQuestionModel model = ExamQuestionMapper.fromQuestion(question);

        assertNotNull(model);
        assertEquals(900L, model.getId());
        assertEquals("GEO-MATCH-01", model.getQuestionCode());
        assertEquals(ExamQuestionMapper.TYPE_MATCHING, model.getQuestionType());
        assertEquals("Match each country with its capital", model.getContent());
        assertEquals("https://cdn.vsat.vn/img/q.png", model.getImageUrl());
        assertEquals("Hanoi is in Vietnam, Paris is in France", model.getExplanation());
        assertEquals("Listening Part 1", model.getPassageTitle());
        assertEquals("Read the dialogue carefully.", model.getPassageText());
        assertEquals("https://cdn.vsat.vn/img/passage.png", model.getPassageImageUrl());
        assertEquals("https://cdn.vsat.vn/audio/part1.mp3", model.getAudioUrl());
        assertTrue(model.isAudioProtected());
        assertEquals(3, model.getAudioMaxPlays());
        assertEquals(Long.valueOf(77L), model.getEffectiveGroupId());

        assertEquals(2, model.getOptions().size());
        assertEquals("1", model.getOptions().get(0).getLabel());
        assertEquals("Capital of Vietnam", model.getOptions().get(0).getText());
        assertEquals("https://cdn.vsat.vn/img/opt1.png", model.getOptions().get(0).getImageUrl());
        assertEquals("3", model.getOptions().get(1).getLabel()); // index 2 in raw list -> "3"
        assertTrue(model.hasOptionId(501L));
        assertFalse(model.hasOptionId(999L));

        assertEquals(2, model.getMatchingChoices().size());
        assertEquals("A", model.getMatchingChoices().get(0).getKey());
        assertEquals("Hanoi", model.getMatchingChoices().get(0).getText());
        assertEquals("B", model.getMatchingChoices().get(1).getKey());
    }

    @Test
    public void fromQuestion_handlesNullIdAndMissingGroupDefaults() {
        Question question = new Question();
        question.setQuestionText("Simple question");
        question.setQuestionGroupId(55L);

        ExamQuestionModel model = ExamQuestionMapper.fromQuestion(question);

        assertNotNull(model);
        assertEquals(0L, model.getId());
        assertEquals(ExamQuestionMapper.TYPE_SINGLE_CHOICE, model.getQuestionType());
        assertNull(model.getPassageText());
        assertNull(model.getAudioUrl());
        assertFalse(model.isAudioProtected());
        assertEquals(AudioPlayLimiter.DEFAULT_MAX_PLAYS, model.getAudioMaxPlays());
        assertEquals(Long.valueOf(55L), model.getEffectiveGroupId());
        assertTrue(model.getOptions().isEmpty());
        assertTrue(model.getMatchingChoices().isEmpty());
    }

    // ─── fromSessionContent ──────────────────────────────────────────────────

    @Test
    public void fromSessionContent_nullReturnsNull() {
        assertNull(ExamQuestionMapper.fromSessionContent(null));
    }

    @Test
    public void fromSessionContent_mapsPassageAudioOptionsAndMatchingChoices() {
        String json = "{"
                + "\"id\":1234,"
                + "\"questionCode\":\"ENG-TF-08\","
                + "\"questionGroupId\":88,"
                + "\"questionGroup\":{"
                + "  \"id\":88,"
                + "  \"title\":\"Reading Passage\","
                + "  \"passageText\":\"The solar system has eight planets.\","
                + "  \"audioUrl\":\"https://cdn.vsat.vn/audio/solar.mp3\","
                + "  \"audioProtected\":true,"
                + "  \"maxPlays\":2"
                + "},"
                + "\"content\":\"Determine whether each statement is true or false\","
                + "\"imageUrl\":\"https://cdn.vsat.vn/img/solar.png\","
                + "\"questionType\":\"TRUE_FALSE\","
                + "\"options\":["
                + "  {\"id\":1,\"content\":\"Earth is the third planet\",\"imageUrl\":\"https://cdn.vsat.vn/e.png\",\"order\":1},"
                + "  {\"id\":2,\"content\":\"Mars is closest to the Sun\",\"order\":2}"
                + "],"
                + "\"matchingChoices\":["
                + "  {\"key\":\"A\",\"text\":\"Choice A\"}"
                + "]"
                + "}";
        SessionQuestionContentResponse dto =
                SharedGson.get().fromJson(json, SessionQuestionContentResponse.class);

        ExamQuestionModel model = ExamQuestionMapper.fromSessionContent(dto);

        assertNotNull(model);
        assertEquals(1234L, model.getId());
        assertEquals("ENG-TF-08", model.getQuestionCode());
        assertEquals(ExamQuestionMapper.TYPE_TRUE_FALSE, model.getQuestionType());
        assertEquals("Determine whether each statement is true or false", model.getContent());
        assertEquals("https://cdn.vsat.vn/img/solar.png", model.getImageUrl());
        assertNull(model.getExplanation());
        assertEquals("Reading Passage", model.getPassageTitle());
        assertEquals("The solar system has eight planets.", model.getPassageText());
        assertEquals("https://cdn.vsat.vn/audio/solar.mp3", model.getAudioUrl());
        assertTrue(model.isAudioProtected());
        assertEquals(2, model.getAudioMaxPlays());

        assertEquals(2, model.getOptions().size());
        assertEquals("a", model.getOptions().get(0).getLabel());
        assertEquals("Earth is the third planet", model.getOptions().get(0).getText());
        assertEquals("https://cdn.vsat.vn/e.png", model.getOptions().get(0).getImageUrl());
        assertEquals("b", model.getOptions().get(1).getLabel());
        assertEquals(1, model.getMatchingChoices().size());
        assertEquals("A", model.getMatchingChoices().get(0).getKey());
        assertEquals("Choice A", model.getMatchingChoices().get(0).getText());
    }

    // ─── resolveMatchingChoiceKeys & filterDisplayableLegendChoices ──────────

    @Test
    public void resolveMatchingChoiceKeys_extractsTrimmedNonEmptyKeys() {
        List<ExamQuestionModel.MatchingChoiceItem> choices = Arrays.asList(
                new ExamQuestionModel.MatchingChoiceItem(" A ", "Alpha"),
                null,
                new ExamQuestionModel.MatchingChoiceItem("   ", "Blank key"),
                new ExamQuestionModel.MatchingChoiceItem(null, "Null key"),
                new ExamQuestionModel.MatchingChoiceItem("E", "Epsilon")
        );

        assertEquals(Arrays.asList("A", "E"),
                ExamQuestionMapper.resolveMatchingChoiceKeys(choices));
    }

    @Test
    public void resolveMatchingChoiceKeys_fallsBackToABCDWhenEmptyOrNull() {
        List<String> expected = Arrays.asList("A", "B", "C", "D");
        assertEquals(expected, ExamQuestionMapper.resolveMatchingChoiceKeys((ExamQuestionModel) null));
        assertEquals(expected, ExamQuestionMapper.resolveMatchingChoiceKeys(
                (List<ExamQuestionModel.MatchingChoiceItem>) null));
        assertEquals(expected, ExamQuestionMapper.resolveMatchingChoiceKeys(Collections.emptyList()));
        assertEquals(expected, ExamQuestionMapper.resolveMatchingChoiceKeys(
                Collections.singletonList(new ExamQuestionModel.MatchingChoiceItem("  ", "ignored"))));
    }

    @Test
    public void filterDisplayableLegendChoices_skipsRedundantKeyEqualsTextAndInvalidItems() {
        List<ExamQuestionModel.MatchingChoiceItem> raw = Arrays.asList(
                new ExamQuestionModel.MatchingChoiceItem("A", "A"),
                new ExamQuestionModel.MatchingChoiceItem(" b ", "B"),
                new ExamQuestionModel.MatchingChoiceItem("C", "  Hydrogen  "),
                new ExamQuestionModel.MatchingChoiceItem("D", "   "),
                new ExamQuestionModel.MatchingChoiceItem(" ", "Oxygen"),
                new ExamQuestionModel.MatchingChoiceItem("E", null),
                null
        );

        List<ExamQuestionModel.MatchingChoiceItem> filtered =
                ExamQuestionMapper.filterDisplayableLegendChoices(raw);

        assertEquals(1, filtered.size());
        assertEquals("C", filtered.get(0).getKey());
        assertEquals("Hydrogen", filtered.get(0).getText());

        assertTrue(ExamQuestionMapper.filterDisplayableLegendChoices((ExamQuestionModel) null).isEmpty());
    }

    @Test
    public void formatMatchingLegendLines_formatsFilteredChoicesOnly() {
        List<ExamQuestionModel.MatchingChoiceItem> raw = Arrays.asList(
                new ExamQuestionModel.MatchingChoiceItem("A", "Hà Nội"),
                new ExamQuestionModel.MatchingChoiceItem("B", "B"),
                new ExamQuestionModel.MatchingChoiceItem("C", "Đà Nẵng")
        );

        assertEquals(Arrays.asList("A. Hà Nội", "C. Đà Nẵng"),
                ExamQuestionMapper.formatMatchingLegendLines(raw));
    }
}
