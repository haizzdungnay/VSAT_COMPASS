package com.example.v_sat_compass.util;

import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Reusable Android 15/16 Edge-to-Edge system-bar inset helper.
 * Applies system-bar padding cleanly without double-insetting child views.
 */
public final class UiInsetsHelper {

    private UiInsetsHelper() {}

    public static void applyEdgeToEdge(AppCompatActivity activity, View rootView) {
        if (activity == null || rootView == null) return;
        EdgeToEdge.enable(activity);
        rootView.setFitsSystemWindows(false);

        final int initialLeft = rootView.getPaddingLeft();
        final int initialTop = rootView.getPaddingTop();
        final int initialRight = rootView.getPaddingRight();
        final int initialBottom = rootView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    initialBottom + bars.bottom
            );
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(rootView);
    }

    /**
     * Edge-to-Edge helper for screens with a BottomNavigationView (e.g. MainActivity):
     * - Top/horizontal system-bar insets are applied to {@code contentContainer} only.
     * - Bottom/horizontal system-bar insets are applied to {@code bottomNavView} only.
     * Prevents double bottom insets when Material BottomNavigationView handles navigation bar height.
     */
    public static void applyEdgeToEdgeWithBottomNav(
            AppCompatActivity activity,
            View contentContainer,
            View bottomNavView
    ) {
        if (activity == null) return;
        EdgeToEdge.enable(activity);

        if (contentContainer != null) {
            contentContainer.setFitsSystemWindows(false);
            final int cLeft = contentContainer.getPaddingLeft();
            final int cTop = contentContainer.getPaddingTop();
            final int cRight = contentContainer.getPaddingRight();
            final int cBottom = contentContainer.getPaddingBottom();

            ViewCompat.setOnApplyWindowInsetsListener(contentContainer, (v, insets) -> {
                Insets bars = insets.getInsets(
                        WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                v.setPadding(
                        cLeft + bars.left,
                        cTop + bars.top,
                        cRight + bars.right,
                        cBottom
                );
                return insets;
            });
            ViewCompat.requestApplyInsets(contentContainer);
        }

        if (bottomNavView != null) {
            bottomNavView.setFitsSystemWindows(false);
            final int bLeft = bottomNavView.getPaddingLeft();
            final int bTop = bottomNavView.getPaddingTop();
            final int bRight = bottomNavView.getPaddingRight();
            final int bBottom = bottomNavView.getPaddingBottom();

            ViewCompat.setOnApplyWindowInsetsListener(bottomNavView, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(
                        bLeft + bars.left,
                        bTop,
                        bRight + bars.right,
                        bBottom + bars.bottom
                );
                return WindowInsetsCompat.CONSUMED;
            });
            ViewCompat.requestApplyInsets(bottomNavView);
        }
    }
}
