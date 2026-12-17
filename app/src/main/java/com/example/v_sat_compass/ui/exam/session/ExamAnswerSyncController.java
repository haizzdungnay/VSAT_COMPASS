package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.repository.ExamSessionRepository;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Coordinates incremental answer saving and debounced short-answer flushing via
 * {@link ShortAnswerSyncHelper} and {@link ExamSessionRepository}.
 */
public class ExamAnswerSyncController {

    private static final long SHORT_ANSWER_DEBOUNCE_MS = 500L;

    public interface SubmitAnswerCallback {
        void onComplete(boolean success);
    }

    private final Context context;
    private final ExamSessionRepository sessionRepository;
    private final ExamSessionStateStore state;
    private final ShortAnswerSyncHelper shortAnswerSyncHelper;
    private final boolean clientSideProcessing;
    private final boolean backendExamContent;
    private final BooleanSupplier isAlive;

    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingShortAnswerSyncRunnable;

    public ExamAnswerSyncController(
            @NonNull Context context,
            @NonNull ExamSessionRepository sessionRepository,
            @NonNull ExamSessionStateStore state,
            @NonNull ShortAnswerSyncHelper shortAnswerSyncHelper,
            boolean clientSideProcessing,
            boolean backendExamContent,
            @NonNull BooleanSupplier isAlive
    ) {
        this.context = context;
        this.sessionRepository = sessionRepository;
        this.state = state;
        this.shortAnswerSyncHelper = shortAnswerSyncHelper;
        this.clientSideProcessing = clientSideProcessing;
        this.backendExamContent = backendExamContent;
        this.isAlive = isAlive;
    }

    @NonNull
    public String onShortAnswerTextChanged(long questionId, @NonNull String rawText) {
        return shortAnswerSyncHelper.onTextChanged(
                questionId, rawText, state.getShortAnswers(), state.getSelectedAnswers());
    }

    public void scheduleDebouncedShortAnswerSync(long questionId) {
        cancelPendingDebounce();
        pendingShortAnswerSyncRunnable = () -> {
            pendingShortAnswerSyncRunnable = null;
            if (!isAlive.getAsBoolean()) {
                return;
            }
            flushDirtyShortAnswer(questionId, null);
        };
        debounceHandler.postDelayed(pendingShortAnswerSyncRunnable, SHORT_ANSWER_DEBOUNCE_MS);
    }

    public void cancelPendingDebounce() {
        if (pendingShortAnswerSyncRunnable != null) {
            debounceHandler.removeCallbacks(pendingShortAnswerSyncRunnable);
            pendingShortAnswerSyncRunnable = null;
        }
    }

    public void flushDirtyShortAnswer(long questionId, @Nullable Runnable onDone) {
        if (!shortAnswerSyncHelper.isDirty(questionId)) {
            if (onDone != null) onDone.run();
            return;
        }
        String raw = state.getShortAnswers().get(questionId);
        String trimmed = raw != null ? raw.trim() : "";
        shortAnswerSyncHelper.markSynced(questionId, trimmed, state.getShortAnswers());
        Map<String, Object> payload = ShortAnswerSyncHelper.buildPayload(trimmed);
        submitAnswer(questionId, null, payload, success -> {
            if (!success) {
                shortAnswerSyncHelper.markDirty(questionId);
            }
            if (onDone != null) onDone.run();
        });
    }

    public void flushAllDirtyShortAnswers() {
        flushAllDirtyShortAnswersThen(null);
    }

    public void flushAllDirtyShortAnswersThen(@Nullable Runnable onAllFinished) {
        cancelPendingDebounce();
        Map<Long, String> dirty = shortAnswerSyncHelper.collectDirtyEntries(state.getShortAnswers());
        if (dirty.isEmpty() || !canSyncRemotely()) {
            for (Map.Entry<Long, String> entry : dirty.entrySet()) {
                shortAnswerSyncHelper.markSynced(entry.getKey(), entry.getValue(), state.getShortAnswers());
            }
            if (onAllFinished != null) onAllFinished.run();
            return;
        }
        AtomicInteger remaining = new AtomicInteger(dirty.size());
        for (Map.Entry<Long, String> entry : dirty.entrySet()) {
            long qId = entry.getKey();
            String val = entry.getValue();
            shortAnswerSyncHelper.markSynced(qId, val, state.getShortAnswers());
            submitAnswer(qId, null, ShortAnswerSyncHelper.buildPayload(val), success -> {
                if (!success) {
                    shortAnswerSyncHelper.markDirty(qId);
                }
                if (remaining.decrementAndGet() == 0 && onAllFinished != null) {
                    onAllFinished.run();
                }
            });
        }
    }

    public void submitAnswer(long questionId, @Nullable Long optionId) {
        submitAnswer(questionId, optionId, null, null);
    }

    public void submitAnswer(
            long questionId,
            @Nullable Long optionId,
            @Nullable Map<String, Object> payload
    ) {
        submitAnswer(questionId, optionId, payload, null);
    }

    public void submitAnswer(
            long questionId,
            @Nullable Long optionId,
            @Nullable Map<String, Object> payload,
            @Nullable SubmitAnswerCallback completionCallback
    ) {
        state.recordCurrentQuestionTime();
        if (!canSyncRemotely()) {
            if (completionCallback != null) completionCallback.onComplete(true);
            return;
        }

        Map<String, Object> body = state.buildSubmitAnswerBody(questionId, optionId, payload);
        sessionRepository.saveAnswer(state.getSessionId(), body,
                new ExamSessionRepository.SessionCallback<Void>() {
                    @Override
                    public void onSuccess(Void data) {
                        if (completionCallback != null) completionCallback.onComplete(true);
                    }

                    @Override
                    public void onError(ExamSessionRepository.SessionError error) {
                        if (backendExamContent && isAlive.getAsBoolean()) {
                            Toast.makeText(context, R.string.exam_save_answer_error, Toast.LENGTH_SHORT).show();
                        }
                        if (completionCallback != null) completionCallback.onComplete(false);
                    }
                });
    }

    private boolean canSyncRemotely() {
        if (clientSideProcessing && !backendExamContent) {
            return false;
        }
        return state.hasRemoteSession() && state.getSessionId() != null;
    }
}
