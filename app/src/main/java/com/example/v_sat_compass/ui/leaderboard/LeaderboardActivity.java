package com.example.v_sat_compass.ui.leaderboard;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.LeaderboardEntry;
import com.example.v_sat_compass.data.model.LeaderboardMe;
import com.example.v_sat_compass.data.repository.LeaderboardRepository;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.example.v_sat_compass.util.UserRoleHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.List;
import java.util.Locale;

/**
 * F9 — leaderboard screen.
 * Lists top opt-in users; toggle controls the current user's opt-in.
 * Users who have not opted in are NOT shown in the list (server filters them).
 */
public class LeaderboardActivity extends AppCompatActivity {

    private static final int DEFAULT_LIMIT = 20;

    private final LeaderboardRepository repository = new LeaderboardRepository();

    private LinearLayout listContainer;
    private TextView tvEmpty;
    private TextView tvBanner;
    private SwitchMaterial switchOptIn;

    /** True while we are programmatically toggling to reflect server state. */
    private boolean syncingFromServer = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        View rootView = buildView();
        setContentView(rootView);
        UiInsetsHelper.applyEdgeToEdge(this, rootView);
        wireOptInListener();
        loadMyStatus();
        loadTop();
    }

    private View buildView() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(ContextCompat.getColor(this, R.color.background));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtils.dpToPx(this, 16);
        root.setPadding(pad, pad, pad, pad);
        scrollView.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headerLp.bottomMargin = UiUtils.dpToPx(this, 12);
        header.setLayoutParams(headerLp);
        root.addView(header);

        TextView title = new TextView(this);
        title.setText(R.string.leaderboard_title);
        title.setTextSize(22);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(title);

        MaterialButton close = new MaterialButton(this);
        close.setText(R.string.btn_close);
        close.setOnClickListener(v -> finish());
        header.addView(close);

        // Opt-in card
        root.addView(buildOptInCard());

        // Empty placeholder
        tvEmpty = new TextView(this);
        tvEmpty.setText(R.string.leaderboard_empty_subtitle);
        tvEmpty.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        tvEmpty.setTextSize(14);
        tvEmpty.setVisibility(View.GONE);
        tvEmpty.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams emptyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        emptyLp.topMargin = UiUtils.dpToPx(this, 20);
        tvEmpty.setLayoutParams(emptyLp);
        root.addView(tvEmpty);

        // List
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        listLp.topMargin = UiUtils.dpToPx(this, 12);
        listContainer.setLayoutParams(listLp);
        root.addView(listContainer);

        return scrollView;
    }

    private View buildOptInCard() {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background));
        card.setRadius(UiUtils.dpToPx(this, 10));
        card.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padH = UiUtils.dpToPx(this, 16);
        int padV = UiUtils.dpToPx(this, 14);
        content.setPadding(padH, padV, padH, padV);
        card.addView(content);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(row);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(col);

        TextView label = new TextView(this);
        label.setText(R.string.leaderboard_opt_in_label);
        label.setTextSize(15);
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        label.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        col.addView(label);

        TextView hint = new TextView(this);
        hint.setText(R.string.leaderboard_opt_in_hint);
        hint.setTextSize(12);
        hint.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        hint.setPadding(0, UiUtils.dpToPx(this, 2), 0, 0);
        col.addView(hint);

        switchOptIn = new SwitchMaterial(this);
        row.addView(switchOptIn);

        tvBanner = new TextView(this);
        tvBanner.setTextSize(12);
        tvBanner.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        tvBanner.setPadding(0, UiUtils.dpToPx(this, 8), 0, 0);
        tvBanner.setVisibility(View.GONE);
        content.addView(tvBanner);

        return card;
    }

    private void wireOptInListener() {
        switchOptIn.setOnCheckedChangeListener((CompoundButton button, boolean checked) -> {
            if (syncingFromServer) return;
            button.setEnabled(false);
            repository.setOptIn(checked, new LeaderboardRepository.MeCallback() {
                @Override
                public void onSuccess(LeaderboardMe me) {
                    if (isFinishing() || isDestroyed()) return;
                    button.setEnabled(true);
                    applyMe(me, /* refreshList= */ true);
                    Toast.makeText(LeaderboardActivity.this,
                            R.string.leaderboard_opt_in_updated, Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onError(String message) {
                    if (isFinishing() || isDestroyed()) return;
                    button.setEnabled(true);
                    // Revert toggle
                    syncingFromServer = true;
                    switchOptIn.setChecked(!checked);
                    syncingFromServer = false;
                    Toast.makeText(LeaderboardActivity.this, message, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void loadMyStatus() {
        repository.getMe(new LeaderboardRepository.MeCallback() {
            @Override
            public void onSuccess(LeaderboardMe me) {
                if (isFinishing() || isDestroyed()) return;
                applyMe(me, /* refreshList= */ false);
            }

            @Override
            public void onError(String message) {
                // Banner stays hidden; the toggle is still usable.
            }
        });
    }

    private void applyMe(LeaderboardMe me, boolean refreshList) {
        if (me == null) return;
        syncingFromServer = true;
        switchOptIn.setChecked(me.isOptIn());
        syncingFromServer = false;

        if (!me.isOptIn()) {
            tvBanner.setVisibility(View.VISIBLE);
            tvBanner.setText(R.string.leaderboard_you_hidden);
        } else {
            tvBanner.setVisibility(View.GONE);
        }
        if (refreshList) loadTop();
    }

    private void loadTop() {
        repository.getTop(DEFAULT_LIMIT, new LeaderboardRepository.EntriesCallback() {
            @Override
            public void onSuccess(List<LeaderboardEntry> entries) {
                if (isFinishing() || isDestroyed()) return;
                renderEntries(entries);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(LeaderboardActivity.this,
                        R.string.leaderboard_load_error, Toast.LENGTH_SHORT).show();
                renderEntries(java.util.Collections.emptyList());
            }
        });
    }

    private void renderEntries(List<LeaderboardEntry> entries) {
        listContainer.removeAllViews();
        boolean empty = entries == null || entries.isEmpty();
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) return;
        long currentUserId = UserRoleHelper.getUserId();
        for (LeaderboardEntry entry : entries) {
            listContainer.addView(buildEntryCard(entry, currentUserId));
        }
    }

    private MaterialCardView buildEntryCard(LeaderboardEntry entry, long currentUserId) {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background));
        card.setRadius(UiUtils.dpToPx(this, 10));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = UiUtils.dpToPx(this, 8);
        card.setLayoutParams(cardLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiUtils.dpToPx(this, 14);
        int padV = UiUtils.dpToPx(this, 12);
        row.setPadding(padH, padV, padH, padV);
        card.addView(row);

        TextView rank = new TextView(this);
        rank.setText(String.format(Locale.US, "#%d", entry.getRank()));
        rank.setTextSize(18);
        rank.setTypeface(null, android.graphics.Typeface.BOLD);
        rank.setTextColor(ContextCompat.getColor(this, R.color.primary));
        rank.setMinWidth(UiUtils.dpToPx(this, 40));
        row.addView(rank);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(UiUtils.dpToPx(this, 12), 0, 0, 0);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(col);

        TextView name = new TextView(this);
        String displayName = entry.getDisplayName() != null && !entry.getDisplayName().isEmpty()
                ? entry.getDisplayName() : "User";
        if (entry.getUserId() != null && entry.getUserId() == currentUserId) {
            name.setText(displayName + "  •  " + getString(R.string.leaderboard_you));
        } else {
            name.setText(displayName);
        }
        name.setTextSize(15);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        col.addView(name);

        TextView meta = new TextView(this);
        meta.setText(getString(R.string.leaderboard_exams_format, entry.getExamCount()));
        meta.setTextSize(12);
        meta.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        col.addView(meta);

        TextView score = new TextView(this);
        score.setText(String.format(Locale.US, "%d", entry.getTotalScore()));
        score.setTextSize(20);
        score.setTypeface(null, android.graphics.Typeface.BOLD);
        score.setTextColor(ContextCompat.getColor(this, R.color.success));
        row.addView(score);

        return card;
    }
}
