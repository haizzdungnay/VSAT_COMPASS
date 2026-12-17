package com.example.v_sat_compass.ui.exam.session;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.ClientSubmitRequest;
import com.example.v_sat_compass.data.model.ExamHistoryEntry;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.repository.ApiCallHelper;
import com.example.v_sat_compass.data.repository.ExamHistoryRepository;
import com.example.v_sat_compass.data.repository.ExamSessionRepository;
import com.example.v_sat_compass.data.repository.GamificationRepository;
import com.example.v_sat_compass.data.repository.OfflineExamSyncRepository;

/**
 * Coordinates exam submission across backend, client-side, and offline queue paths,
 * persists review snapshots, records history/gamification, and navigates to {@link ExamResultActivity}.
 */
public class ExamSessionSubmitter {

    public interface Host {
        boolean isAlive();
        void onStopTimer();
        void onRestartTimer(long remainingMillis);
    }

    private final Activity activity;
    private final long examId;
    @Nullable private final String examTitle;
    @Nullable private final String examSubject;
    private final boolean clientSideProcessing;
    private final boolean backendExamContent;
    private final ExamSessionRepository sessionRepository;
    private final ExamSessionStateStore state;
    private final ExamAnswerSyncController answerSyncController;
    private final ExamProctoringController proctoringController;
    private final Host host;

    private boolean sessionSubmitted;
    private boolean submissionInProgress;

    public ExamSessionSubmitter(
            @NonNull Activity activity,
            long examId,
            @Nullable String examTitle,
            @Nullable String examSubject,
            boolean clientSideProcessing,
            boolean backendExamContent,
            @NonNull ExamSessionRepository sessionRepository,
            @NonNull ExamSessionStateStore state,
            @NonNull ExamAnswerSyncController answerSyncController,
            @NonNull ExamProctoringController proctoringController,
            @NonNull Host host
    ) {
        this.activity = activity;
        this.examId = examId;
        this.examTitle = examTitle;
        this.examSubject = examSubject;
        this.clientSideProcessing = clientSideProcessing;
        this.backendExamContent = backendExamContent;
        this.sessionRepository = sessionRepository;
        this.state = state;
        this.answerSyncController = answerSyncController;
        this.proctoringController = proctoringController;
        this.host = host;
    }

    public boolean isSessionSubmitted() {
        return sessionSubmitted;
    }

    public boolean isSubmissionBlocked() {
        return submissionInProgress || sessionSubmitted;
    }

    public void submitExam() {
        if (submissionInProgress || sessionSubmitted) {
            return;
        }
        submissionInProgress = true;
        state.recordCurrentQuestionTime();
        host.onStopTimer();

        if (backendExamContent && state.hasRemoteSession()) {
            answerSyncController.flushAllDirtyShortAnswersThen(this::submitBackendExam);
            return;
        }

        answerSyncController.flushAllDirtyShortAnswers();
        sessionSubmitted = true;
        proctoringController.stopLockTask();

        if (clientSideProcessing) {
            submitClientSessionToServerOrQueue();
            return;
        }

        if (!state.hasRemoteSession() || state.getSessionId() == null) {
            enqueueOfflineAndOpenPendingResult();
            return;
        }

        sessionRepository.submitSession(state.getSessionId(),
                new ExamSessionRepository.SessionCallback<ExamSession>() {
                    @Override
                    public void onSuccess(ExamSession data) {
                        if (!host.isAlive()) return;
                        openResultWithServerScore(data);
                    }

                    @Override
                    public void onError(ExamSessionRepository.SessionError error) {
                        if (!host.isAlive()) return;
                        if (error != null && error.isNetworkError()) {
                            enqueueOfflineAndOpenPendingResult();
                        } else {
                            restoreAfterSubmitFailure(resolveSessionErrorMessage(
                                    error, "Lỗi nộp bài. Vui lòng thử lại."));
                        }
                    }
                });
    }

    private void submitBackendExam() {
        if (!host.isAlive()) {
            return;
        }
        Long sessionId = state.getSessionId();
        if (sessionId == null) {
            restoreAfterSubmitFailure(activity.getString(R.string.exam_no_backend_session));
            return;
        }

        sessionRepository.submitSession(sessionId,
                new ExamSessionRepository.SessionCallback<ExamSession>() {
                    @Override
                    public void onSuccess(ExamSession data) {
                        if (!host.isAlive()) return;
                        sessionSubmitted = true;
                        proctoringController.stopLockTask();
                        BackendReviewSnapshotStore.saveSnapshot(
                                activity,
                                examId,
                                sessionId,
                                state.getQuestionIds(),
                                state.getBackendQuestionCache(),
                                state.buildAllAnswerPayloadsJson()
                        );
                        openResultWithServerScore(data);
                    }

                    @Override
                    public void onError(ExamSessionRepository.SessionError error) {
                        if (!host.isAlive()) return;
                        String fallback = activity.getString(R.string.exam_submit_error);
                        String message = (error != null && error.isNetworkError())
                                ? fallback
                                : resolveSessionErrorMessage(error, fallback);
                        restoreAfterSubmitFailure(message);
                    }
                });
    }

    private void submitClientSessionToServerOrQueue() {
        int total = resolveEffectiveTotal();
        int timeSpentSeconds = state.getElapsedSeconds();

        if (!state.isOfflineDownloadedSession()
                && state.hasRemoteSession()
                && state.getSessionId() != null) {
            ClientSubmitRequest resultBody = new ClientSubmitRequest(
                    null, null, total, timeSpentSeconds, state.buildClientSubmitAnswers());
            sessionRepository.submitClientResult(state.getSessionId(), resultBody,
                    new ExamSessionRepository.SessionCallback<ExamSession>() {
                        @Override
                        public void onSuccess(ExamSession data) {
                            if (!host.isAlive()) return;
                            openResultWithServerScore(data);
                        }

                        @Override
                        public void onError(ExamSessionRepository.SessionError error) {
                            if (!host.isAlive()) return;
                            enqueueOfflineAndOpenPendingResult();
                        }
                    });
            return;
        }
        enqueueOfflineAndOpenPendingResult();
    }

    private void restoreAfterSubmitFailure(String errorMessage) {
        submissionInProgress = false;
        sessionSubmitted = false;
        if (state.getRemainingTimeMillis() > 0L) {
            host.onRestartTimer(state.getRemainingTimeMillis());
        }
        proctoringController.startLockTaskIfNeeded(false);
        Toast.makeText(activity, errorMessage, Toast.LENGTH_LONG).show();
    }

    private void openResultWithServerScore(ExamSession result) {
        String answersJson = state.buildSelectedAnswersJson();
        String payloadsJson = state.buildAllAnswerPayloadsJson();
        BackendReviewSnapshotStore.saveAnswerPayloads(activity, examId, payloadsJson);

        int resultTotal = result.getTotalQuestions() > 0
                ? result.getTotalQuestions()
                : state.getTotalQuestions();
        int resultTime = result.getTimeSpentSeconds() > 0
                ? result.getTimeSpentSeconds()
                : state.getElapsedSeconds();
        boolean scoreReleased = result.isScoreReleased();
        boolean answersReleased = result.isAnswersReleased();
        String resolvedVariantCode = result.getVariantCode() != null
                ? result.getVariantCode()
                : state.getVariantCode();
        Long sessionId = state.getSessionId();
        long resolvedSessionId = result.getId() != null
                ? result.getId()
                : (sessionId != null ? sessionId : 0L);

        if (scoreReleased) {
            ExamHistoryEntry historyEntry = new ExamHistoryEntry(
                    examId,
                    examTitle != null ? examTitle : result.getExamTitle(),
                    examSubject,
                    resultTotal,
                    result.getCorrectAnswers(),
                    result.getScorePercentage(),
                    resultTime,
                    answersJson
            );
            final Context appCtx = activity.getApplicationContext();
            ExamHistoryRepository.getInstance().saveEntry(
                    activity,
                    historyEntry,
                    () -> Toast.makeText(appCtx, R.string.history_save_error, Toast.LENGTH_LONG).show()
            );
            GamificationRepository.getInstance().recordExamCompleted(
                    activity, result.getCorrectAnswers(), resultTotal);
        }

        Intent intent = new Intent(activity, ExamResultActivity.class);
        intent.putExtra("session_id", resolvedSessionId > 0L ? resolvedSessionId : System.currentTimeMillis());
        intent.putExtra("score", result.getScorePercentage());
        if (result.getRawScore() != null) {
            intent.putExtra("raw_score", result.getRawScore());
        }
        if (result.getMaxRawScore() != null) {
            intent.putExtra("max_raw_score", result.getMaxRawScore());
        }
        intent.putExtra("correct", result.getCorrectAnswers());
        intent.putExtra("total", resultTotal);
        intent.putExtra("time_spent", resultTime);
        intent.putExtra("exam_id", examId);
        intent.putExtra("exam_title", examTitle);
        intent.putExtra("exam_subject", examSubject != null ? examSubject : "");
        intent.putExtra("selected_answers_json", answersJson);
        intent.putExtra(ExamReviewActivity.EXTRA_ANSWER_PAYLOADS_JSON, payloadsJson);
        intent.putExtra("score_pending", false);
        intent.putExtra("score_released", scoreReleased);
        intent.putExtra("answers_released", answersReleased);
        intent.putExtra("result_policy", result.getResultPolicy());
        intent.putExtra("result_available_at", result.getResultAvailableAt());
        intent.putExtra("variant_code", resolvedVariantCode);
        intent.putExtra("has_remote_session", state.hasRemoteSession() && resolvedSessionId > 0L);
        activity.startActivity(intent);
        activity.finish();
    }

    private void enqueueOfflineAndOpenPendingResult() {
        int total = resolveEffectiveTotal();
        int timeSpentSeconds = state.getElapsedSeconds();
        String answersJson = state.buildSelectedAnswersJson();
        String payloadsJson = state.buildAllAnswerPayloadsJson();
        BackendReviewSnapshotStore.saveAnswerPayloads(activity, examId, payloadsJson);

        OfflineExamSyncRepository.getInstance().enqueueResult(
                activity,
                OfflineExamSyncRepository.item(
                        examId, null, null, total, timeSpentSeconds, state.buildOfflineSyncAnswers())
        );

        Long sessionId = state.getSessionId();
        Intent intent = new Intent(activity, ExamResultActivity.class);
        intent.putExtra("session_id", sessionId != null ? sessionId : System.currentTimeMillis());
        intent.putExtra("score_pending", true);
        intent.putExtra("total", total);
        intent.putExtra("time_spent", timeSpentSeconds);
        intent.putExtra("exam_id", examId);
        intent.putExtra("exam_title", examTitle);
        intent.putExtra("exam_subject", examSubject != null ? examSubject : "");
        intent.putExtra("selected_answers_json", answersJson);
        intent.putExtra(ExamReviewActivity.EXTRA_ANSWER_PAYLOADS_JSON, payloadsJson);
        activity.startActivity(intent);
        activity.finish();
    }

    private int resolveEffectiveTotal() {
        int total = state.getTotalQuestions();
        return total <= 0 ? Math.max(state.getQuestionIds().size(), 1) : total;
    }

    @NonNull
    static String resolveSessionErrorMessage(
            @Nullable ExamSessionRepository.SessionError error,
            @NonNull String fallback
    ) {
        if (error == null) {
            return fallback;
        }
        String msg = error.getMessage();
        if (msg == null || msg.trim().isEmpty()
                || ApiCallHelper.MSG_INVALID_SERVER_RESPONSE.equals(msg)
                || msg.startsWith("HTTP ")) {
            return fallback;
        }
        return msg.trim();
    }
}
