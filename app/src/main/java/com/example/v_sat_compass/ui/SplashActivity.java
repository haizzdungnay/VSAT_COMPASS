package com.example.v_sat_compass.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.example.v_sat_compass.MainActivity;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.ui.auth.LoginActivity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DELAY_MS = 1000L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService authCheckExecutor;
    private Runnable launchRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authCheckExecutor = Executors.newSingleThreadExecutor();
        launchRunnable = () -> {
            if (authCheckExecutor == null || authCheckExecutor.isShutdown()) {
                return;
            }
            authCheckExecutor.execute(() -> {
                boolean loggedIn = ApiClient.isLoggedIn();
                mainHandler.post(() -> navigate(loggedIn));
            });
        };
        mainHandler.postDelayed(launchRunnable, SPLASH_DELAY_MS);
    }

    private void navigate(boolean loggedIn) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (loggedIn) {
            startActivity(new Intent(this, MainActivity.class));
        } else {
            startActivity(new Intent(this, LoginActivity.class));
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (launchRunnable != null) {
            mainHandler.removeCallbacks(launchRunnable);
            launchRunnable = null;
        }
        mainHandler.removeCallbacksAndMessages(null);
        if (authCheckExecutor != null) {
            authCheckExecutor.shutdownNow();
            authCheckExecutor = null;
        }
    }
}
