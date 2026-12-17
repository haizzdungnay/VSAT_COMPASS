package com.example.v_sat_compass.ui.exam.session;

import android.os.CountDownTimer;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;

import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Lifecycle-safe wrapper around {@link CountDownTimer} for {@link ExamSessionActivity}.
 * Guards every tick/finish callback with an activity-alive check and nulls the timer on cancel.
 */
public class ExamTimerController {

    private static final long URGENT_THRESHOLD_MS = 300_000L;

    public interface Listener {
        void onTick(long remainingMillis);
        void onTimeExpired();
    }

    private final TextView tvTimer;
    private final BooleanSupplier isActivityAlive;
    private final Listener listener;
    private CountDownTimer timer;
    private long remainingTimeMillis;

    public ExamTimerController(
            @NonNull TextView tvTimer,
            @NonNull BooleanSupplier isActivityAlive,
            @NonNull Listener listener
    ) {
        this.tvTimer = tvTimer;
        this.isActivityAlive = isActivityAlive;
        this.listener = listener;
    }

    public void start(long durationMillis) {
        stop();
        remainingTimeMillis = Math.max(0L, durationMillis);
        timer = new CountDownTimer(remainingTimeMillis, 1000L) {
            @Override
            public void onTick(long ms) {
                if (!isActivityAlive.getAsBoolean()) {
                    stop();
                    return;
                }
                remainingTimeMillis = ms;
                int minutes = (int) (ms / 60_000L);
                int seconds = (int) ((ms % 60_000L) / 1000L);
                tvTimer.setText(String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds));
                if (ms < URGENT_THRESHOLD_MS) {
                    tvTimer.setBackgroundResource(R.drawable.bg_timer_red);
                    tvTimer.setTextColor(ContextCompat.getColor(tvTimer.getContext(), R.color.white));
                }
                listener.onTick(ms);
            }

            @Override
            public void onFinish() {
                timer = null;
                if (!isActivityAlive.getAsBoolean()) {
                    return;
                }
                remainingTimeMillis = 0L;
                tvTimer.setText("00:00");
                listener.onTimeExpired();
            }
        }.start();
    }

    public void stop() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    public long getRemainingTimeMillis() {
        return remainingTimeMillis;
    }
}
