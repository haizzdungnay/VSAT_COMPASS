package com.example.v_sat_compass.data.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ScoreConstantsTest {

    @Test
    public void constants_matchVsat2026Scale150() {
        assertEquals(150, ScoreConstants.VSAT_MAX_SCORE);
        assertEquals(1.5, ScoreConstants.PERCENT_TO_VSAT, 0.0001);
        assertEquals(60, ScoreConstants.WEAK_TOPIC_THRESHOLD_PERCENT);
    }

    @Test
    public void toVsatScore_convertsAndClampsCorrectly() {
        assertEquals(0, ScoreConstants.toVsatScore(0.0));
        assertEquals(75, ScoreConstants.toVsatScore(50.0));
        assertEquals(120, ScoreConstants.toVsatScore(80.0));
        assertEquals(135, ScoreConstants.toVsatScore(90.0));
        assertEquals(150, ScoreConstants.toVsatScore(100.0));
        assertEquals(0, ScoreConstants.toVsatScore(-10.0));
        assertEquals(150, ScoreConstants.toVsatScore(120.0));
    }

    @Test
    public void resolveRawScore_prefersServerRawScoreAndFallsBackToPercentage() {
        assertEquals(128, ScoreConstants.resolveRawScore(127.6, 150.0, 50.0));
        assertEquals(90, ScoreConstants.resolveRawScore(null, 150.0, 60.0));
        assertEquals(150, ScoreConstants.resolveMaxScore(null));
        assertEquals(150, ScoreConstants.resolveMaxScore(0.0));
        assertEquals(150, ScoreConstants.resolveMaxScore(150.0));
        assertEquals(100, ScoreConstants.resolveMaxScore(100.0));
    }
}
