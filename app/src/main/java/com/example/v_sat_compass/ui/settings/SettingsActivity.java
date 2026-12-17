package com.example.v_sat_compass.ui.settings;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.notification.NotificationHelper;
import com.example.v_sat_compass.notification.ReminderScheduler;
import com.example.v_sat_compass.util.NotificationPreferences;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;

/**
 * F8 — local notification settings screen.
 *
 * Wires the F8 WorkManager reminder:
 *   - master switch
 *   - time picker
 *   - opt-in for the streak-hint copy
 *   - POST_NOTIFICATIONS permission flow on Android 13+
 */
public class SettingsActivity extends AppCompatActivity {

    private static final String TAG = "SettingsActivity";

    private SwitchMaterial switchEnabled;
    private SwitchMaterial switchStreak;
    private TextView tvTimeValue;
    private TextView tvStatusBanner;
    private LinearLayout sectionReminder;
    private MaterialButton btnSave;

    private ActivityResultLauncher<String> requestPostNotifications;
    private boolean permissionDeniedByUser = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestPostNotifications = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    permissionDeniedByUser = !granted;
                    refreshBannerAndControls();
                });
        LinearLayout root = buildView();
        setContentView(root);
        UiInsetsHelper.applyEdgeToEdge(this, root);
        bindFromPrefs();
        refreshBannerAndControls();
    }

    private LinearLayout buildView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.background));
        int pad = UiUtils.dpToPx(this, 16);
        root.setPadding(pad, pad, pad, pad);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header);

        TextView title = new TextView(this);
        title.setText(R.string.settings_title);
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(title);

        MaterialButton close = new MaterialButton(this);
        close.setText(R.string.btn_close);
        close.setOnClickListener(v -> finish());
        header.addView(close);

        tvStatusBanner = new TextView(this);
        tvStatusBanner.setTextSize(13);
        int bannerPadV = UiUtils.dpToPx(this, 10);
        tvStatusBanner.setPadding(0, bannerPadV, 0, bannerPadV);
        root.addView(tvStatusBanner);

        // Reminder section
        sectionReminder = new LinearLayout(this);
        sectionReminder.setOrientation(LinearLayout.VERTICAL);
        root.addView(sectionReminder);

        sectionReminder.addView(sectionTitle(getString(R.string.settings_section_reminder)));

        // Master switch
        sectionReminder.addView(buildSwitchRow(
                R.string.settings_reminder_enabled,
                R.id.switchReminderEnabled,
                (button, checked) -> {
                    if (checked && !NotificationHelper.hasPostPermission(this)) {
                        requestPostNotificationsIfNeeded();
                    }
                    refreshBannerAndControls();
                }
        ));
        switchEnabled = sectionReminder.findViewById(R.id.switchReminderEnabled);

        // Time picker row
        sectionReminder.addView(buildTimeRow());
        tvTimeValue = sectionReminder.findViewById(R.id.tvTimeValue);

        // Streak copy switch
        sectionReminder.addView(buildSwitchRow(
                R.string.settings_streak_reminder,
                R.id.switchStreakReminder,
                null));
        switchStreak = sectionReminder.findViewById(R.id.switchStreakReminder);

        // Save button
        btnSave = new MaterialButton(this);
        btnSave.setText(R.string.settings_save);
        btnSave.setOnClickListener(v -> saveAndSchedule());
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        saveLp.topMargin = UiUtils.dpToPx(this, 16);
        btnSave.setLayoutParams(saveLp);
        sectionReminder.addView(btnSave);

        return root;
    }

    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(15);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiUtils.dpToPx(this, 8);
        lp.bottomMargin = UiUtils.dpToPx(this, 8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private MaterialCardView buildSwitchRow(
            int titleRes,
            int switchId,
            CompoundButton.OnCheckedChangeListener listener
    ) {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background));
        card.setRadius(UiUtils.dpToPx(this, 10));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = UiUtils.dpToPx(this, 8);
        card.setLayoutParams(cardLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiUtils.dpToPx(this, 14);
        int padV = UiUtils.dpToPx(this, 12);
        row.setPadding(padH, padV, padH, padV);
        card.addView(row);

        TextView title = new TextView(this);
        title.setText(titleRes);
        title.setTextSize(14);
        title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(title);

        SwitchMaterial sw = new SwitchMaterial(this);
        sw.setId(switchId);
        row.addView(sw);
        if (listener != null) {
            sw.setOnCheckedChangeListener(listener);
        }
        return card;
    }

    private MaterialCardView buildTimeRow() {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background));
        card.setRadius(UiUtils.dpToPx(this, 10));
        card.setClickable(true);
        card.setFocusable(true);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = UiUtils.dpToPx(this, 8);
        card.setLayoutParams(cardLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = UiUtils.dpToPx(this, 14);
        row.setPadding(pad, pad, pad, pad);
        card.addView(row);

        TextView label = new TextView(this);
        label.setText(R.string.settings_reminder_time_label);
        label.setTextSize(14);
        label.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label);

        TextView value = new TextView(this);
        value.setId(R.id.tvTimeValue);
        value.setTextSize(15);
        value.setTypeface(null, android.graphics.Typeface.BOLD);
        value.setTextColor(ContextCompat.getColor(this, R.color.primary));
        value.setHint(R.string.settings_reminder_time_hint);
        row.addView(value);

        card.setOnClickListener(v -> showTimePicker());
        value.setOnClickListener(v -> showTimePicker());
        return card;
    }

    private void showTimePicker() {
        int h = NotificationPreferences.getReminderHour();
        int m = NotificationPreferences.getReminderMinute();
        new TimePickerDialog(this, (view, hourOfDay, minute) -> {
            NotificationPreferences.setReminderTime(hourOfDay, minute);
            renderTime();
        }, h, m, true).show();
    }

    private void bindFromPrefs() {
        switchEnabled.setChecked(NotificationPreferences.isReminderEnabled());
        switchStreak.setChecked(NotificationPreferences.isStreakReminderEnabled());
        renderTime();
    }

    private void renderTime() {
        if (tvTimeValue != null) {
            tvTimeValue.setText(NotificationPreferences.formatReminderTime());
        }
    }

    private void refreshBannerAndControls() {
        boolean permGranted = NotificationHelper.hasPostPermission(this);
        boolean enabled = switchEnabled != null && switchEnabled.isChecked();

        if (!enabled || permGranted) {
            tvStatusBanner.setVisibility(View.GONE);
            return;
        }

        boolean shouldShowRationale = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ActivityCompat.shouldShowRequestPermissionRationale(
                        this, Manifest.permission.POST_NOTIFICATIONS);

        if (permissionDeniedByUser) {
            tvStatusBanner.setText(R.string.settings_permission_denied);
        } else if (shouldShowRationale) {
            tvStatusBanner.setText(R.string.settings_permission_rationale);
        } else {
            tvStatusBanner.setText(R.string.settings_permission_rationale);
        }
        tvStatusBanner.setTextColor(ContextCompat.getColor(this, R.color.error));
        tvStatusBanner.setVisibility(View.VISIBLE);
    }

    private void requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        try {
            requestPostNotifications.launch(Manifest.permission.POST_NOTIFICATIONS);
        } catch (Exception e) {
            Log.w(TAG, "Unable to launch POST_NOTIFICATIONS permission request", e);
        }
    }

    private void saveAndSchedule() {
        boolean enabled = switchEnabled.isChecked();
        NotificationPreferences.setReminderEnabled(enabled);
        NotificationPreferences.setStreakReminderEnabled(switchStreak.isChecked());
        NotificationPreferences.setReminderTime(
                NotificationPreferences.getReminderHour(),
                NotificationPreferences.getReminderMinute());

        if (enabled && !NotificationHelper.hasPostPermission(this)) {
            requestPostNotificationsIfNeeded();
        }

        ReminderScheduler.apply(getApplicationContext());
        Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show();
        refreshBannerAndControls();
    }
}
