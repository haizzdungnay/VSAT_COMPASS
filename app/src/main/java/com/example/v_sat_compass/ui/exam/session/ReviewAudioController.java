package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Manages unlimited audio replay and protected-audio refresh state for {@link ExamReviewActivity}.
 */
public class ReviewAudioController {

    private static final String TAG = "ReviewAudioController";

    private final Context context;
    private final long examId;
    private final OfflineExamRepository offlineExamRepository;
    private final View layoutReviewAudio;
    private final MaterialButton btnPlayPause;
    private final TextView tvStatus;
    private final BooleanSupplier isAlive;

    private final Set<Long> refreshedProtectedQuestionIds = new HashSet<>();
    private boolean refreshInFlight;
    private MediaPlayer mediaPlayer;
    private String currentAudioKey;
    private boolean isPlaying;

    public ReviewAudioController(
            @NonNull Context context,
            long examId,
            @NonNull OfflineExamRepository offlineExamRepository,
            @NonNull View layoutReviewAudio,
            @NonNull MaterialButton btnPlayPause,
            @NonNull TextView tvStatus,
            @NonNull BooleanSupplier isAlive
    ) {
        this.context = context;
        this.examId = examId;
        this.offlineExamRepository = offlineExamRepository;
        this.layoutReviewAudio = layoutReviewAudio;
        this.btnPlayPause = btnPlayPause;
        this.tvStatus = tvStatus;
        this.isAlive = isAlive;
    }

    public boolean needsProtectedAudioRefresh(
            long questionId,
            @Nullable QuestionGroup group,
            boolean answersLockedByPolicy,
            long backendSessionId
    ) {
        return group != null
                && group.isAudioProtected()
                && UiUtils.isBlank(group.getAudioUrl())
                && !answersLockedByPolicy
                && backendSessionId > 0L
                && !refreshedProtectedQuestionIds.contains(questionId);
    }

    public void markQuestionRefreshed(long questionId) {
        refreshedProtectedQuestionIds.add(questionId);
    }

    public void setRefreshInFlight(boolean refreshInFlight) {
        this.refreshInFlight = refreshInFlight;
    }

    public void bind(@Nullable QuestionGroup group, boolean answersLockedByPolicy) {
        if (group == null) {
            layoutReviewAudio.setVisibility(View.GONE);
            return;
        }
        boolean hasAudioUrl = !UiUtils.isBlank(group.getAudioUrl());
        File localAudio = group.getId() != null
                ? offlineExamRepository.getDecryptedAudioFile(context, examId, group.getId())
                : null;
        boolean hasLocalAudio = localAudio != null && localAudio.exists();

        if (hasAudioUrl || hasLocalAudio) {
            layoutReviewAudio.setVisibility(View.VISIBLE);
            btnPlayPause.setEnabled(true);
            btnPlayPause.setText(isPlaying ? "Tạm dừng" : "Nghe Audio");
            tvStatus.setText(isPlaying ? "Đang phát audio…" : "Audio bài nghe");
            btnPlayPause.setOnClickListener(v -> handlePlayPause(group));
        } else if (group.isAudioProtected()) {
            layoutReviewAudio.setVisibility(View.VISIBLE);
            btnPlayPause.setEnabled(false);
            if (answersLockedByPolicy) {
                btnPlayPause.setText("Audio khóa");
                tvStatus.setText("Audio sẽ mở sau khi đáp án được công bố");
            } else if (refreshInFlight) {
                btnPlayPause.setText("Đang tải…");
                tvStatus.setText("Đang tải audio bài nghe…");
            } else {
                btnPlayPause.setText("Không khả dụng");
                tvStatus.setText("Audio bảo vệ hiện không khả dụng");
            }
            btnPlayPause.setOnClickListener(null);
        } else {
            layoutReviewAudio.setVisibility(View.GONE);
        }
    }

    public void release() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (IllegalStateException e) {
                Log.w(TAG, "Review audio stop ignored in invalid state", e);
            }
            safeRelease(mediaPlayer);
            mediaPlayer = null;
        }
        isPlaying = false;
        currentAudioKey = null;
        if (isAlive.getAsBoolean()) {
            btnPlayPause.setText("Nghe Audio");
            tvStatus.setText("Audio bài nghe");
        }
    }

    private void handlePlayPause(QuestionGroup group) {
        String audioUrl = group.getAudioUrl() != null ? group.getAudioUrl().trim() : "";
        long groupId = group.getId() != null ? group.getId() : Math.abs((long) audioUrl.hashCode());
        File localAudio = offlineExamRepository.getDecryptedAudioFile(context, examId, groupId);
        boolean hasLocalAudio = localAudio != null && localAudio.exists();
        if (audioUrl.isEmpty() && !hasLocalAudio) {
            return;
        }
        String audioKey = hasLocalAudio ? localAudio.getAbsolutePath() : audioUrl;

        if (isPlaying) {
            if (mediaPlayer != null) {
                try {
                    mediaPlayer.pause();
                } catch (IllegalStateException e) {
                    Log.w(TAG, "Failed to pause review MediaPlayer", e);
                }
            }
            isPlaying = false;
            btnPlayPause.setText("Tiếp tục");
            tvStatus.setText("Tạm dừng");
            return;
        }

        if (mediaPlayer != null && audioKey.equals(currentAudioKey)) {
            try {
                mediaPlayer.start();
                isPlaying = true;
                btnPlayPause.setText("Tạm dừng");
                tvStatus.setText("Đang phát audio…");
                return;
            } catch (IllegalStateException e) {
                Log.w(TAG, "Failed to resume review MediaPlayer, recreating", e);
            }
        }

        release();
        currentAudioKey = audioKey;
        mediaPlayer = new MediaPlayer();
        try {
            String dataSource = hasLocalAudio
                    ? localAudio.getAbsolutePath()
                    : OfflineExamRepository.resolveAudioUrl(audioUrl);
            mediaPlayer.setDataSource(dataSource);
            tvStatus.setText("Đang tải audio…");
            mediaPlayer.setOnPreparedListener(mp -> {
                if (!isAlive.getAsBoolean() || mp != mediaPlayer) {
                    safeRelease(mp);
                    return;
                }
                mp.start();
                isPlaying = true;
                btnPlayPause.setText("Tạm dừng");
                tvStatus.setText("Đang phát audio…");
            });
            mediaPlayer.setOnCompletionListener(mp -> {
                isPlaying = false;
                if (isAlive.getAsBoolean()) {
                    btnPlayPause.setText("Nghe lại");
                    tvStatus.setText("Đã phát xong");
                }
            });
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                isPlaying = false;
                if (isAlive.getAsBoolean()) {
                    btnPlayPause.setText("Lỗi phát audio");
                    tvStatus.setText("Lỗi phát audio");
                }
                return true;
            });
            mediaPlayer.prepareAsync();
        } catch (Exception e) {
            Log.w(TAG, "Failed to prepare review audio", e);
            isPlaying = false;
            if (isAlive.getAsBoolean()) {
                btnPlayPause.setText("Lỗi phát audio");
                tvStatus.setText("Lỗi phát audio");
            }
        }
    }

    private static void safeRelease(@Nullable MediaPlayer player) {
        if (player == null) {
            return;
        }
        try {
            player.release();
        } catch (RuntimeException e) {
            Log.w(TAG, "Failed to release review MediaPlayer", e);
        }
    }
}
