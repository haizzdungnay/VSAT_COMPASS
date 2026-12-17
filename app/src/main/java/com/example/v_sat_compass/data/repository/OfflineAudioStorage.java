package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.util.Log;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.OfflineExamBundle;
import com.example.v_sat_compass.data.model.QuestionGroup;

import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Manages encrypted offline listening audio ({@code .vsa}) files, temporary decrypted
 * {@code .mp3} playback cache files, URL resolution, and leak-free OkHttp audio downloads.
 */
public final class OfflineAudioStorage {

    private static final String TAG = "OfflineAudioStorage";
    private static final String AUDIO_DIR_PREFIX = "offline_exams/audio/";
    private static final String AUDIO_CACHE_PREFIX = "vsat_audio_";
    private static final String AUDIO_CACHE_SUFFIX = ".mp3";
    private static final String AUDIO_ENCRYPTED_SUFFIX = ".vsa";

    private static final OkHttpClient DOWNLOAD_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build();

    private final byte[] magicHeader;

    public OfflineAudioStorage(byte[] magicHeader) {
        this.magicHeader = magicHeader;
    }

    public static String resolveAudioUrl(String audioUrl) {
        if (audioUrl == null) {
            return null;
        }
        String trimmed = audioUrl.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String base = ApiClient.getCurrentBaseUrl();
        if (base == null) {
            return trimmed;
        }
        if (trimmed.startsWith("/")) {
            int apiIdx = base.indexOf("/api/");
            String host = apiIdx != -1 ? base.substring(0, apiIdx) : base.replaceAll("/+$", "");
            return host + trimmed;
        }
        return base.endsWith("/") ? base + trimmed : base + "/" + trimmed;
    }

    public byte[] downloadAudioBytes(String audioUrl) throws IOException {
        String resolvedUrl = resolveAudioUrl(audioUrl);
        if (resolvedUrl == null || resolvedUrl.isEmpty()) {
            throw new IOException("Audio URL is empty");
        }
        Request request = new Request.Builder()
                .url(resolvedUrl)
                .get()
                .build();
        try (Response response = DOWNLOAD_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("HTTP error " + response.code() + " while fetching " + resolvedUrl);
            }
            ResponseBody body = response.body();
            return body != null ? body.bytes() : new byte[0];
        }
    }

    public void downloadBundleAudios(
            Context context,
            long examId,
            OfflineExamBundle bundle,
            byte[] keyBytes
    ) {
        if (bundle == null || bundle.getQuestions() == null) {
            return;
        }
        Set<Long> downloadedGroups = new HashSet<>();
        for (OfflineExamBundle.QuestionBundleItem item : bundle.getQuestions()) {
            QuestionGroup qg = item != null ? item.getQuestionGroup() : null;
            if (qg == null || qg.getAudioUrl() == null) {
                continue;
            }
            String audioUrl = qg.getAudioUrl().trim();
            if (audioUrl.isEmpty()) {
                continue;
            }
            long groupId = qg.getId() != null ? qg.getId() : Math.abs((long) audioUrl.hashCode());
            if (!downloadedGroups.add(groupId)) {
                continue;
            }
            try {
                byte[] bytes = downloadAudioBytes(audioUrl);
                if (bytes != null && bytes.length > 0) {
                    saveEncryptedAudio(context, examId, groupId, bytes, keyBytes);
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to download audio for group " + groupId + ": " + e.getMessage());
            }
        }
    }

    public File saveEncryptedAudio(
            Context context,
            long examId,
            long groupId,
            byte[] plainAudioBytes,
            byte[] keyBytes
    ) throws IOException {
        if (context == null) {
            throw new IOException("Context cannot be null");
        }
        byte[] encrypted;
        try {
            encrypted = OfflineCryptoHelper.encrypt(plainAudioBytes, keyBytes, magicHeader);
        } catch (GeneralSecurityException e) {
            throw new IOException("Failed to encrypt audio with AES-GCM", e);
        }

        File targetFile = audioFile(context, examId, groupId);
        OfflineCryptoHelper.writeAtomically(targetFile, encrypted);
        return targetFile;
    }

    public File getDecryptedAudioFile(
            Context context,
            long examId,
            long groupId,
            byte[] keyBytes
    ) {
        if (context == null) {
            return null;
        }
        File encryptedFile = audioFile(context, examId, groupId);
        if (!encryptedFile.exists()) {
            return null;
        }
        try {
            byte[] fileBytes = OfflineCryptoHelper.readAllBytes(encryptedFile);
            byte[] decryptedBytes = OfflineCryptoHelper.decrypt(fileBytes, keyBytes, magicHeader);
            File tempAudioFile = new File(
                    context.getCacheDir(),
                    AUDIO_CACHE_PREFIX + examId + "_" + groupId + AUDIO_CACHE_SUFFIX);
            OfflineCryptoHelper.writeAtomically(tempAudioFile, decryptedBytes);
            return tempAudioFile;
        } catch (Exception e) {
            Log.w(TAG, "getDecryptedAudioFile failed for exam " + examId + " group " + groupId, e);
            return null;
        }
    }

    public void deleteExamAudio(Context context, long examId) {
        if (context == null) {
            return;
        }
        File audioDir = new File(context.getFilesDir(), AUDIO_DIR_PREFIX + examId);
        if (audioDir.exists()) {
            File[] files = audioDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    f.delete();
                }
            }
            audioDir.delete();
        }
        clearDecryptedAudioCache(context, examId);
    }

    public void clearDecryptedAudioCache(Context context, long examId) {
        clearCacheFilesByPrefix(context, AUDIO_CACHE_PREFIX + examId + "_");
    }

    public void clearAllDecryptedAudioCache(Context context) {
        clearCacheFilesByPrefix(context, AUDIO_CACHE_PREFIX);
    }

    private void clearCacheFilesByPrefix(Context context, String prefix) {
        if (context == null) {
            return;
        }
        File cacheDir = context.getCacheDir();
        if (cacheDir == null || !cacheDir.exists()) {
            return;
        }
        File[] tempFiles = cacheDir.listFiles(
                (dir, name) -> name.startsWith(prefix) && name.endsWith(AUDIO_CACHE_SUFFIX));
        if (tempFiles != null) {
            for (File f : tempFiles) {
                f.delete();
            }
        }
    }

    private static File audioFile(Context context, long examId, long groupId) {
        return new File(
                context.getFilesDir(),
                AUDIO_DIR_PREFIX + examId + "/" + groupId + AUDIO_ENCRYPTED_SUFFIX
        );
    }
}
