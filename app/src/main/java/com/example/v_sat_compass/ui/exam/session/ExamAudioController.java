package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.data.model.QuestionGroup;
import com.example.v_sat_compass.data.model.session.AudioPlayResponse;
import com.example.v_sat_compass.data.repository.ExamSessionRepository;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.util.AudioPlayLimiter;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.Map;

/**
 * Manages English Listening audio playback, play-count quotas, offline decrypted audio lookup,
 * and server-protected audio stream requests for {@link ExamSessionActivity}.
 */
public class ExamAudioController {

    private static final String TAG = "ExamAudioController";

    public interface Host {
        boolean isAlive();
        @Nullable Long getActiveRemoteSessionId();
        @Nullable QuestionGroup getActiveQuestionGroup();
    }

    private final Context context;
    private final long examId;
    private final ExamSessionRepository sessionRepository;
    private final OfflineExamRepository offlineExamRepository;
    private final View layoutAudioPlayer;
    private final MaterialButton btnPlayPause;
    private final TextView tvRemainingPlays;
    private final Host host;
    private final AudioPlayLimiter playLimiter = new AudioPlayLimiter();

    private MediaPlayer audioPlayer;
    private Long currentAudioGroupId;
    private boolean isPlaying;
    private boolean isPaused;
    private boolean requestInFlight;

    public ExamAudioController(
            @NonNull Context context,
            long examId,
            @NonNull ExamSessionRepository sessionRepository,
            @NonNull OfflineExamRepository offlineExamRepository,
            @NonNull View layoutAudioPlayer,
            @NonNull MaterialButton btnPlayPause,
            @NonNull TextView tvRemainingPlays,
            @NonNull Host host
    ) {
        this.context = context;
        this.examId = examId;
        this.sessionRepository = sessionRepository;
        this.offlineExamRepository = offlineExamRepository;
        this.layoutAudioPlayer = layoutAudioPlayer;
        this.btnPlayPause = btnPlayPause;
        this.tvRemainingPlays = tvRemainingPlays;
        this.host = host;
    }

    public void syncPlayCountsFromServer() {
        Long remoteSessionId = host.getActiveRemoteSessionId();
        if (remoteSessionId == null) {
            return;
        }
        sessionRepository.getAudioPlays(remoteSessionId,
                new ExamSessionRepository.SessionCallback<Map<String, Integer>>() {
                    @Override
                    public void onSuccess(Map<String, Integer> counts) {
                        if (!host.isAlive() || counts == null) {
                            return;
                        }
                        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                            String key = entry.getKey();
                            Integer count = entry.getValue();
                            if (key != null && key.startsWith("g:") && count != null) {
                                try {
                                    long groupId = Long.parseLong(key.substring(2));
                                    playLimiter.setPlayCount(groupId, count);
                                } catch (NumberFormatException e) {
                                    Log.w(TAG, "Ignoring malformed audio play key: " + key, e);
                                }
                            }
                        }
                        if (currentAudioGroupId != null) {
                            QuestionGroup activeGroup = host.getActiveQuestionGroup();
                            if (activeGroup != null) {
                                updateUi(currentAudioGroupId, activeGroup);
                            }
                        }
                    }

                    @Override
                    public void onError(ExamSessionRepository.SessionError error) {
                        Log.w(TAG, "Failed to sync server audio play counts: "
                                + (error != null ? error.getMessage() : "unknown"));
                    }
                });
    }

    public void bind(@Nullable QuestionGroup group) {
        boolean hasAudio = group != null && (!UiUtils.isBlank(group.getAudioUrl()) || group.isAudioProtected());
        if (!hasAudio) {
            layoutAudioPlayer.setVisibility(View.GONE);
            if (currentAudioGroupId != null || audioPlayer != null) {
                release();
            }
            return;
        }

        layoutAudioPlayer.setVisibility(View.VISIBLE);
        long groupId = resolveGroupId(group);
        int maxPlays = group.getMaxPlays() != null ? group.getMaxPlays() : AudioPlayLimiter.DEFAULT_MAX_PLAYS;
        playLimiter.setGroupMaxPlays(groupId, maxPlays);

        if (currentAudioGroupId != null && !currentAudioGroupId.equals(groupId)) {
            release();
        }
        if (audioPlayer != null && (isPlaying || isPaused)) {
            currentAudioGroupId = groupId;
        }
        updateUi(groupId, group);
    }

    public void release() {
        isPlaying = false;
        isPaused = false;
        if (audioPlayer != null) {
            try {
                if (audioPlayer.isPlaying()) {
                    audioPlayer.stop();
                }
            } catch (IllegalStateException e) {
                Log.w(TAG, "Audio player stop ignored in invalid state", e);
            }
            safeReleasePlayer(audioPlayer);
            audioPlayer = null;
        }
        currentAudioGroupId = null;
        if (host.isAlive()) {
            btnPlayPause.setText("Nghe Audio");
        }
    }

    private void updateUi(long groupId, QuestionGroup group) {
        int remaining = playLimiter.getRemainingPlays(groupId);
        int max = playLimiter.getMaxPlays(groupId);
        tvRemainingPlays.setText("Lượt nghe còn lại: " + remaining + "/" + max);

        boolean canResume = playLimiter.canResumePausedPlayback(
                audioPlayer != null, isPaused, currentAudioGroupId, groupId);

        if (requestInFlight) {
            btnPlayPause.setEnabled(false);
            btnPlayPause.setText("Đang tải…");
        } else if (isPlaying) {
            btnPlayPause.setEnabled(true);
            btnPlayPause.setText("Tạm dừng");
        } else if (canResume) {
            btnPlayPause.setEnabled(true);
            btnPlayPause.setText("Tiếp tục");
        } else if (remaining <= 0) {
            btnPlayPause.setEnabled(false);
            btnPlayPause.setText("Hết lượt nghe");
        } else {
            btnPlayPause.setEnabled(true);
            btnPlayPause.setText("Nghe Audio");
        }

        btnPlayPause.setOnClickListener(v -> handlePlayPause(groupId, group));
    }

    private void handlePlayPause(long groupId, QuestionGroup group) {
        if (requestInFlight) {
            return;
        }
        String fallbackAudioUrl = group != null ? group.getAudioUrl() : null;

        if (isPlaying) {
            pauseCurrentPlayer();
            return;
        }

        if (playLimiter.canResumePausedPlayback(audioPlayer != null, isPaused, currentAudioGroupId, groupId)) {
            if (resumePausedPlayer()) {
                return;
            }
        }

        if (!playLimiter.canPlay(groupId)) {
            btnPlayPause.setEnabled(false);
            btnPlayPause.setText("Hết lượt nghe");
            return;
        }

        File localAudio = offlineExamRepository.getDecryptedAudioFile(context, examId, groupId);
        if (localAudio != null && localAudio.exists()) {
            playLimiter.recordPlay(groupId);
            updateUi(groupId, group);
            startPlayerWithSource(groupId, localAudio.getAbsolutePath());
            return;
        }

        Long remoteSessionId = host.getActiveRemoteSessionId();
        if (remoteSessionId != null && group != null && group.getId() != null) {
            requestServerProtectedAudio(remoteSessionId, groupId, group, fallbackAudioUrl);
            return;
        }

        if (UiUtils.isBlank(fallbackAudioUrl)) {
            Toast.makeText(context, "Không tìm thấy tệp âm thanh cho câu hỏi này", Toast.LENGTH_SHORT).show();
            return;
        }
        playLimiter.recordPlay(groupId);
        updateUi(groupId, group);
        startPlayerWithSource(groupId, OfflineExamRepository.resolveAudioUrl(fallbackAudioUrl));
    }

    private void pauseCurrentPlayer() {
        if (audioPlayer != null) {
            try {
                audioPlayer.pause();
                isPaused = true;
            } catch (IllegalStateException e) {
                Log.w(TAG, "Failed to pause audio player, resetting", e);
                release();
            }
        }
        isPlaying = false;
        if (host.isAlive()) {
            btnPlayPause.setText(isPaused ? "Tiếp tục" : "Nghe Audio");
        }
    }

    private boolean resumePausedPlayer() {
        try {
            audioPlayer.start();
            isPlaying = true;
            isPaused = false;
            btnPlayPause.setText("Tạm dừng");
            return true;
        } catch (IllegalStateException e) {
            Log.w(TAG, "Failed to resume paused audio player, resetting", e);
            release();
            return false;
        }
    }

    private void requestServerProtectedAudio(
            long remoteSessionId,
            long groupId,
            QuestionGroup group,
            @Nullable String fallbackAudioUrl
    ) {
        requestInFlight = true;
        updateUi(groupId, group);
        sessionRepository.recordAudioPlay(remoteSessionId, "g:" + group.getId(),
                new ExamSessionRepository.SessionCallback<AudioPlayResponse>() {
                    @Override
                    public void onSuccess(AudioPlayResponse data) {
                        requestInFlight = false;
                        if (!host.isAlive()) {
                            return;
                        }
                        if (data.getMaxPlays() > 0) {
                            playLimiter.setGroupMaxPlays(groupId, data.getMaxPlays());
                        }
                        playLimiter.setPlayCount(groupId, data.getPlayCount());
                        String streamUrl = !UiUtils.isBlank(data.getAudioUrl())
                                ? data.getAudioUrl()
                                : fallbackAudioUrl;
                        updateUi(groupId, group);
                        if (!UiUtils.isBlank(streamUrl)) {
                            startPlayerWithSource(groupId, OfflineExamRepository.resolveAudioUrl(streamUrl));
                        } else {
                            Toast.makeText(context,
                                    "Không có đường dẫn âm thanh cho phần nghe này", Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onError(ExamSessionRepository.SessionError error) {
                        requestInFlight = false;
                        if (!host.isAlive()) {
                            return;
                        }
                        if (error != null && error.hasStatusCode(409)) {
                            playLimiter.setPlayCount(groupId, playLimiter.getMaxPlays(groupId));
                            updateUi(groupId, group);
                            Toast.makeText(context,
                                    "Đã hết số lượt nghe tối đa cho phần nghe này", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (error != null && error.isNetworkError()) {
                            if (!UiUtils.isBlank(fallbackAudioUrl) && !group.isAudioProtected()) {
                                playLimiter.recordPlay(groupId);
                                updateUi(groupId, group);
                                startPlayerWithSource(groupId, OfflineExamRepository.resolveAudioUrl(fallbackAudioUrl));
                            } else {
                                updateUi(groupId, group);
                                Toast.makeText(context, "Lỗi mạng khi tải phần nghe", Toast.LENGTH_SHORT).show();
                            }
                            return;
                        }
                        updateUi(groupId, group);
                        Toast.makeText(context, "Không thể tải âm thanh từ máy chủ", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void startPlayerWithSource(long groupId, String dataSource) {
        release();
        audioPlayer = new MediaPlayer();
        currentAudioGroupId = groupId;
        try {
            audioPlayer.setDataSource(dataSource);
            audioPlayer.setOnPreparedListener(mp -> {
                if (!host.isAlive() || mp != audioPlayer) {
                    safeReleasePlayer(mp);
                    return;
                }
                mp.start();
                isPlaying = true;
                isPaused = false;
                btnPlayPause.setText("Tạm dừng");
            });
            audioPlayer.setOnCompletionListener(mp -> {
                isPlaying = false;
                isPaused = false;
                safeReleasePlayer(mp);
                if (audioPlayer == mp) {
                    audioPlayer = null;
                }
                currentAudioGroupId = null;
                if (!host.isAlive()) {
                    return;
                }
                int rem = playLimiter.getRemainingPlays(groupId);
                int max = playLimiter.getMaxPlays(groupId);
                tvRemainingPlays.setText("Lượt nghe còn lại: " + rem + "/" + max);
                btnPlayPause.setEnabled(rem > 0);
                btnPlayPause.setText(rem <= 0 ? "Hết lượt nghe" : "Nghe lại");
            });
            audioPlayer.setOnErrorListener((mp, what, extra) -> {
                isPlaying = false;
                isPaused = false;
                safeReleasePlayer(mp);
                if (audioPlayer == mp) {
                    audioPlayer = null;
                }
                currentAudioGroupId = null;
                if (host.isAlive()) {
                    btnPlayPause.setText("Lỗi phát audio");
                }
                return true;
            });
            audioPlayer.prepareAsync();
        } catch (Exception e) {
            Log.w(TAG, "Failed to prepare audio data source", e);
            release();
            if (host.isAlive()) {
                btnPlayPause.setText("Lỗi phát audio");
            }
        }
    }

    private static long resolveGroupId(QuestionGroup group) {
        if (group.getId() != null) {
            return group.getId();
        }
        String key = group.getAudioUrl() != null ? group.getAudioUrl() : "protected";
        return Math.abs((long) key.hashCode());
    }

    private static void safeReleasePlayer(@Nullable MediaPlayer player) {
        if (player == null) {
            return;
        }
        try {
            player.release();
        } catch (RuntimeException e) {
            Log.w(TAG, "Failed to release MediaPlayer cleanly", e);
        }
    }
}
