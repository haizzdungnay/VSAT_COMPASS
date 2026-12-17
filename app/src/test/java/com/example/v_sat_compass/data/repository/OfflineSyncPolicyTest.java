package com.example.v_sat_compass.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.repository.OfflineSyncPolicy.StartDecision;
import com.example.v_sat_compass.data.repository.OfflineSyncPolicy.SubmitDecision;
import com.example.v_sat_compass.data.repository.OfflineSyncPolicy.SyncOutcome;

import org.junit.Test;

public class OfflineSyncPolicyTest {

    // ─── isUnrecoverableClientError ──────────────────────────────────────────

    @Test
    public void isUnrecoverableClientError_returnsTrueForPermanent4xx() {
        assertTrue(OfflineSyncPolicy.isUnrecoverableClientError(400));
        assertTrue(OfflineSyncPolicy.isUnrecoverableClientError(404));
        assertTrue(OfflineSyncPolicy.isUnrecoverableClientError(405));
        assertTrue(OfflineSyncPolicy.isUnrecoverableClientError(409));
        assertTrue(OfflineSyncPolicy.isUnrecoverableClientError(410));
        assertTrue(OfflineSyncPolicy.isUnrecoverableClientError(422));
        assertTrue(OfflineSyncPolicy.isUnrecoverableClientError(499));
    }

    @Test
    public void isUnrecoverableClientError_returnsFalseForTransient4xxAndNon4xx() {
        // Transient auth / timeout / rate limit must NOT be treated as unrecoverable
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(401));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(403));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(408));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(429));

        // 2xx / 3xx / 5xx / 0 are not client errors
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(0));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(200));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(302));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(500));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(502));
        assertFalse(OfflineSyncPolicy.isUnrecoverableClientError(503));
    }

    // ─── classifyStartFailure ────────────────────────────────────────────────

    @Test
    public void classifyStartFailure_404_returnsStartFailed404() {
        assertEquals(StartDecision.START_FAILED_404, OfflineSyncPolicy.classifyStartFailure(404));
    }

    @Test
    public void classifyStartFailure_unrecoverable4xx_returnsDeadLetter() {
        assertEquals(StartDecision.DEAD_LETTER, OfflineSyncPolicy.classifyStartFailure(400));
        assertEquals(StartDecision.DEAD_LETTER, OfflineSyncPolicy.classifyStartFailure(409));
        assertEquals(StartDecision.DEAD_LETTER, OfflineSyncPolicy.classifyStartFailure(422));
    }

    @Test
    public void classifyStartFailure_transientAuthTimeoutRateLimitAnd5xx_returnsRetryLater() {
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(401));
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(403));
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(408));
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(429));
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(500));
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(502));
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(503));
        assertEquals(StartDecision.RETRY_LATER, OfflineSyncPolicy.classifyStartFailure(504));
    }

    // ─── classifySubmitResponse ──────────────────────────────────────────────

    @Test
    public void classifySubmitResponse_2xxSuccessful_returnsSynced() {
        assertEquals(SubmitDecision.SYNCED, OfflineSyncPolicy.classifySubmitResponse(true, 200));
        assertEquals(SubmitDecision.SYNCED, OfflineSyncPolicy.classifySubmitResponse(true, 201));
        assertEquals(SubmitDecision.SYNCED, OfflineSyncPolicy.classifySubmitResponse(true, 204));
    }

    @Test
    public void classifySubmitResponse_409Conflict_treatedAsAlreadySynced() {
        assertEquals(SubmitDecision.SYNCED, OfflineSyncPolicy.classifySubmitResponse(false, 409));
    }

    @Test
    public void classifySubmitResponse_404NotFound_returnsResetSession() {
        assertEquals(SubmitDecision.RESET_SESSION, OfflineSyncPolicy.classifySubmitResponse(false, 404));
    }

    @Test
    public void classifySubmitResponse_unrecoverable4xx_returnsDeadLetter() {
        assertEquals(SubmitDecision.DEAD_LETTER, OfflineSyncPolicy.classifySubmitResponse(false, 400));
        assertEquals(SubmitDecision.DEAD_LETTER, OfflineSyncPolicy.classifySubmitResponse(false, 415));
        assertEquals(SubmitDecision.DEAD_LETTER, OfflineSyncPolicy.classifySubmitResponse(false, 422));
    }

    @Test
    public void classifySubmitResponse_transient4xxAnd5xx_returnsRetryLater() {
        assertEquals(SubmitDecision.RETRY_LATER, OfflineSyncPolicy.classifySubmitResponse(false, 401));
        assertEquals(SubmitDecision.RETRY_LATER, OfflineSyncPolicy.classifySubmitResponse(false, 403));
        assertEquals(SubmitDecision.RETRY_LATER, OfflineSyncPolicy.classifySubmitResponse(false, 408));
        assertEquals(SubmitDecision.RETRY_LATER, OfflineSyncPolicy.classifySubmitResponse(false, 429));
        assertEquals(SubmitDecision.RETRY_LATER, OfflineSyncPolicy.classifySubmitResponse(false, 500));
        assertEquals(SubmitDecision.RETRY_LATER, OfflineSyncPolicy.classifySubmitResponse(false, 502));
        assertEquals(SubmitDecision.RETRY_LATER, OfflineSyncPolicy.classifySubmitResponse(false, 503));
    }

    // ─── Attempt Cap & SyncOutcome ───────────────────────────────────────────

    @Test
    public void shouldMoveToDeadLetter_enforcesFiveAttemptCap() {
        assertEquals(5, OfflineSyncPolicy.MAX_RESET_ATTEMPTS);
        assertFalse(OfflineSyncPolicy.shouldMoveToDeadLetter(0));
        assertFalse(OfflineSyncPolicy.shouldMoveToDeadLetter(1));
        assertFalse(OfflineSyncPolicy.shouldMoveToDeadLetter(4));
        assertTrue(OfflineSyncPolicy.shouldMoveToDeadLetter(5));
        assertTrue(OfflineSyncPolicy.shouldMoveToDeadLetter(6));
        assertTrue(OfflineSyncPolicy.shouldMoveToDeadLetter(50));
    }

    @Test
    public void syncOutcome_factoriesPopulateFlagsCorrectly() {
        SyncOutcome synced = SyncOutcome.synced();
        assertTrue(synced.synced);
        assertNull(synced.remoteSessionId);
        assertFalse(synced.resetSessionId);
        assertFalse(synced.startFailed404);
        assertFalse(synced.isRetryableNotFound());

        SyncOutcome pending = SyncOutcome.pending(777L);
        assertFalse(pending.synced);
        assertEquals(Long.valueOf(777L), pending.remoteSessionId);
        assertFalse(pending.resetSessionId);
        assertFalse(pending.startFailed404);
        assertFalse(pending.isRetryableNotFound());

        SyncOutcome reset = SyncOutcome.resetSession();
        assertFalse(reset.synced);
        assertNull(reset.remoteSessionId);
        assertTrue(reset.resetSessionId);
        assertFalse(reset.startFailed404);
        assertTrue(reset.isRetryableNotFound());

        SyncOutcome start404 = SyncOutcome.startFailed404();
        assertFalse(start404.synced);
        assertNull(start404.remoteSessionId);
        assertFalse(start404.resetSessionId);
        assertTrue(start404.startFailed404);
        assertTrue(start404.isRetryableNotFound());
    }

    @Test
    public void syncOutcome_deadLetterReason_distinguishesStart404FromSessionReset() {
        String startReason = SyncOutcome.startFailed404().deadLetterReason();
        String resetReason = SyncOutcome.resetSession().deadLetterReason();

        assertTrue(startReason.contains("404"));
        assertTrue(startReason.contains("5"));
        assertTrue(resetReason.contains("404"));
        assertTrue(resetReason.contains("5"));
        assertFalse(startReason.equals(resetReason));
    }
}
