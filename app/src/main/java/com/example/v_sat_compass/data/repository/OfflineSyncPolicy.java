package com.example.v_sat_compass.data.repository;

/**
 * Pure Java HTTP status classification and retry/dead-letter transition policy for offline
 * exam result synchronization. Protects student attempts from silent loss on transient
 * auth, timeout, rate-limit, and server errors.
 */
public final class OfflineSyncPolicy {

    public static final int MAX_RESET_ATTEMPTS = 5;

    public enum StartDecision {
        START_FAILED_404,
        DEAD_LETTER,
        RETRY_LATER
    }

    public enum SubmitDecision {
        SYNCED,
        RESET_SESSION,
        DEAD_LETTER,
        RETRY_LATER
    }

    public static final class SyncOutcome {
        public final boolean synced;
        public final Long remoteSessionId;
        public final boolean resetSessionId;
        public final boolean startFailed404;

        private SyncOutcome(boolean synced, Long remoteSessionId, boolean resetSessionId, boolean startFailed404) {
            this.synced = synced;
            this.remoteSessionId = remoteSessionId;
            this.resetSessionId = resetSessionId;
            this.startFailed404 = startFailed404;
        }

        public static SyncOutcome synced() {
            return new SyncOutcome(true, null, false, false);
        }

        public static SyncOutcome pending(Long remoteSessionId) {
            return new SyncOutcome(false, remoteSessionId, false, false);
        }

        public static SyncOutcome resetSession() {
            return new SyncOutcome(false, null, true, false);
        }

        public static SyncOutcome startFailed404() {
            return new SyncOutcome(false, null, false, true);
        }

        public boolean isRetryableNotFound() {
            return startFailed404 || resetSessionId;
        }

        public String deadLetterReason() {
            return startFailed404
                    ? "Exam unlisted after 5 attempts: HTTP 404"
                    : "Exceeded 5 session resets on 404";
        }
    }

    private OfflineSyncPolicy() {}

    /**
     * True for unrecoverable 4xx client errors (all 4xx except 401, 403, 408, 429).
     * 404 and 409 have dedicated transitions handled before this check.
     */
    public static boolean isUnrecoverableClientError(int httpCode) {
        return httpCode >= 400 && httpCode < 500
                && httpCode != 401 && httpCode != 403 && httpCode != 408 && httpCode != 429;
    }

    public static StartDecision classifyStartFailure(int httpCode) {
        if (httpCode == 404) {
            return StartDecision.START_FAILED_404;
        }
        if (isUnrecoverableClientError(httpCode)) {
            return StartDecision.DEAD_LETTER;
        }
        // 401 Unauthorized, 403 Forbidden, 408, 429, 5xx MUST remain pending to avoid offline data loss.
        return StartDecision.RETRY_LATER;
    }

    public static SubmitDecision classifySubmitResponse(boolean isSuccessful, int httpCode) {
        if (isSuccessful || httpCode == 409) {
            return SubmitDecision.SYNCED;
        }
        if (httpCode == 404) {
            return SubmitDecision.RESET_SESSION;
        }
        if (isUnrecoverableClientError(httpCode)) {
            return SubmitDecision.DEAD_LETTER;
        }
        return SubmitDecision.RETRY_LATER;
    }

    public static boolean shouldMoveToDeadLetter(int attemptCount) {
        return attemptCount >= MAX_RESET_ATTEMPTS;
    }
}
