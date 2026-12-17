package com.example.v_sat_compass.ui.exam.session;

import android.app.Activity;
import android.util.Log;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.BuildConfig;
import com.example.v_sat_compass.data.model.proctoring.ProctoringViolationType;
import com.example.v_sat_compass.data.repository.ExamSessionRepository;
import com.example.v_sat_compass.util.ProctoringMonitor;

import java.util.HashMap;
import java.util.Map;

/**
 * Owns {@link ProctoringMonitor}, lock-task pinning, grace window handling, and backend
 * violation reporting for {@link ExamSessionActivity}.
 */
public class ExamProctoringController {

    private static final String TAG = "ExamProctoring";
    private static final long LOCK_TASK_GRACE_WINDOW_MS = 3000L;

    public interface Host {
        @Nullable Long getActiveRemoteSessionId();
        boolean isSubmissionBlocked();
        void onAutoSubmitTriggered();
    }

    private final Activity activity;
    private final ExamSessionRepository sessionRepository;
    private final ProctoringMonitor proctoringMonitor;
    private final Host host;

    private boolean lockTaskStarted;
    private long lockTaskStartTimestamp;

    public ExamProctoringController(
            @NonNull Activity activity,
            boolean isScheduledMock,
            @NonNull ExamSessionRepository sessionRepository,
            @NonNull Host host
    ) {
        this.activity = activity;
        this.sessionRepository = sessionRepository;
        this.proctoringMonitor = new ProctoringMonitor(isScheduledMock);
        this.host = host;

        if ((isScheduledMock || !BuildConfig.DEBUG) && activity.getWindow() != null) {
            activity.getWindow().setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE
            );
        }
    }

    @NonNull
    public ProctoringMonitor getMonitor() {
        return proctoringMonitor;
    }

    public boolean isProctoringActive() {
        return proctoringMonitor.isProctoringActive();
    }

    public void startLockTaskIfNeeded(boolean sessionSubmitted) {
        if (isProctoringActive() && !lockTaskStarted && !sessionSubmitted) {
            try {
                activity.startLockTask();
                lockTaskStarted = true;
                lockTaskStartTimestamp = System.currentTimeMillis();
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to enter lock task mode", e);
            }
        }
    }

    public void stopLockTask() {
        if (lockTaskStarted) {
            try {
                activity.stopLockTask();
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to exit lock task mode cleanly", e);
            }
            lockTaskStarted = false;
        }
    }

    public void onWindowFocusChanged(boolean hasFocus) {
        if (host.isSubmissionBlocked()) {
            return;
        }
        if (System.currentTimeMillis() - lockTaskStartTimestamp < LOCK_TASK_GRACE_WINDOW_MS) {
            return;
        }
        if (!hasFocus && isProctoringActive() && !activity.isFinishing()) {
            recordViolation(ProctoringViolationType.FOCUS_LOST, "Mất tiêu điểm cửa sổ thi");
        }
    }

    public void onMultiWindowModeChanged(boolean isInMultiWindowMode) {
        if (host.isSubmissionBlocked()) {
            return;
        }
        if (isInMultiWindowMode && isProctoringActive() && !activity.isFinishing()) {
            recordViolation(
                    ProctoringViolationType.MULTI_WINDOW_DETECTED,
                    "Phát hiện mở đa cửa sổ chia đôi màn hình"
            );
        }
    }

    public void onStop() {
        if (host.isSubmissionBlocked()) {
            return;
        }
        if (isProctoringActive() && !activity.isFinishing()) {
            recordViolation(
                    ProctoringViolationType.APP_BACKGROUNDED,
                    "Rời khỏi ứng dụng khi đang làm bài thi"
            );
        }
    }

    private void recordViolation(ProctoringViolationType type, String reason) {
        int count = proctoringMonitor.recordViolation(type, reason);
        Long remoteSessionId = host.getActiveRemoteSessionId();
        if (remoteSessionId != null) {
            Map<String, Object> body = new HashMap<>();
            body.put("violationType", type.name());
            body.put("details", reason);
            body.put("violationCount", count);
            sessionRepository.reportViolation(remoteSessionId, body);
        }
        if (proctoringMonitor.shouldAutoSubmit()) {
            Toast.makeText(
                    activity,
                    "Vi phạm giám sát quá số lần quy định (" + count + "/"
                            + ProctoringMonitor.MAX_VIOLATIONS + "). Hệ thống tự động thu bài!",
                    Toast.LENGTH_LONG
            ).show();
            host.onAutoSubmitTriggered();
        } else {
            Toast.makeText(
                    activity,
                    "Cảnh báo vi phạm (" + count + "/"
                            + ProctoringMonitor.MAX_VIOLATIONS + "): " + reason,
                    Toast.LENGTH_SHORT
            ).show();
        }
    }
}
