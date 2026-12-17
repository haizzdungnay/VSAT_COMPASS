package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.OfflineExamBundle;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.util.SecurePreferencesHelper;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Repository for offline encrypted exam bundles.
 * Uses AES-256-GCM with a random per-device key protected by Android Keystore (EncryptedSharedPreferences).
 */
public class OfflineExamRepository {

    private static final String TAG = "OfflineExamRepo";
    private static final String DIR_NAME = "offline_exams";
    private static final String FILE_EXTENSION = ".vsat";
    private static final String PREF_OFFLINE_AES_KEY = "offline_bundle_aes_key_v2";
    private static final int AES_KEY_SIZE_BYTES = 32;

    private static final byte[] MAGIC_HEADER = new byte[]{'V', 'S', 'A', 'T', 0x02};
    private static final byte[] EPHEMERAL_IN_MEMORY_KEY = generateRandomKeyBytes();

    private static volatile OfflineExamRepository instance;

    private final ExecutorService executor;
    private final Handler mainHandler;
    private final Gson gson;
    private final KeyProvider keyProvider;

    public interface KeyProvider {
        byte[] getKeyBytes(Context context);
    }

    OfflineExamRepository(ExecutorService executor, Handler mainHandler, Gson gson) {
        this(executor, mainHandler, gson, new KeystorePrefsKeyProvider());
    }

    OfflineExamRepository(ExecutorService executor, Handler mainHandler, Gson gson, KeyProvider keyProvider) {
        this.executor = executor;
        this.mainHandler = mainHandler;
        this.gson = gson;
        this.keyProvider = keyProvider != null ? keyProvider : new KeystorePrefsKeyProvider();
    }

    public static OfflineExamRepository getInstance() {
        if (instance == null) {
            synchronized (OfflineExamRepository.class) {
                if (instance == null) {
                    instance = new OfflineExamRepository(
                            Executors.newSingleThreadExecutor(),
                            new Handler(Looper.getMainLooper()),
                            new Gson(),
                            new KeystorePrefsKeyProvider()
                    );
                }
            }
        }
        return instance;
    }

    private static byte[] generateRandomKeyBytes() {
        byte[] key = new byte[AES_KEY_SIZE_BYTES];
        new SecureRandom().nextBytes(key);
        return key;
    }

    private static final class KeystorePrefsKeyProvider implements KeyProvider {
        @Override
        public synchronized byte[] getKeyBytes(Context context) {
            SharedPreferences prefs = SecurePreferencesHelper.getPrefs(context);
            String encoded = prefs.getString(PREF_OFFLINE_AES_KEY, null);
            if (encoded != null && !encoded.isEmpty()) {
                byte[] decoded = Base64.getDecoder().decode(encoded);
                if (decoded.length == 16 || decoded.length == 32) {
                    return decoded;
                }
            }
            byte[] newKey = generateRandomKeyBytes();
            prefs.edit()
                    .putString(PREF_OFFLINE_AES_KEY, Base64.getEncoder().encodeToString(newKey))
                    .apply();
            return newKey;
        }
    }

    public interface DownloadCallback {
        void onSuccess(OfflineExamBundle bundle);
        void onError(String message);
    }

    public interface DeleteCallback {
        void onSuccess();
        void onError(String message);
    }

    public interface ListDownloadedCallback {
        void onLoaded(List<DownloadedExam> exams, long totalBytes);
    }

    public interface QuestionIdsCallback {
        void onResult(List<Long> ids);
    }

    public interface QuestionCallback {
        void onResult(Question question);
    }

    public void downloadExam(Context context, long examId, DownloadCallback callback) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            try {
                com.example.v_sat_compass.data.api.ExamApi api =
                        com.example.v_sat_compass.data.api.ApiClient.getClient()
                                .create(com.example.v_sat_compass.data.api.ExamApi.class);

                retrofit2.Response<ApiResponse<OfflineExamBundle>> response =
                        api.downloadExamBundle(examId).execute();

                if (!response.isSuccessful() || response.body() == null || response.body().getData() == null) {
                    String err = "Lỗi tải đề thi (HTTP " + response.code() + ")";
                    mainHandler.post(() -> callback.onError(err));
                    return;
                }

                OfflineExamBundle bundle = response.body().getData();
                saveBundle(appCtx, examId, bundle);

                if (bundle.getQuestions() != null) {
                    java.util.Set<Long> downloadedGroups = new java.util.HashSet<>();
                    for (OfflineExamBundle.QuestionBundleItem item : bundle.getQuestions()) {
                        com.example.v_sat_compass.data.model.QuestionGroup qg = item.getQuestionGroup();
                        if (qg != null && qg.getAudioUrl() != null) {
                            String audioUrl = qg.getAudioUrl().trim();
                            if (!audioUrl.isEmpty()) {
                                long groupId = qg.getId() != null ? qg.getId() : (long) Math.abs(audioUrl.hashCode());
                                if (!downloadedGroups.contains(groupId)) {
                                    downloadedGroups.add(groupId);
                                    try {
                                        byte[] bytes = downloadAudioBytes(audioUrl);
                                        if (bytes != null && bytes.length > 0) {
                                            saveEncryptedAudio(appCtx, examId, groupId, bytes);
                                        }
                                    } catch (Exception e) {
                                        Log.w(TAG, "Failed to download audio for group " + groupId + ": " + e.getMessage());
                                    }
                                }
                            }
                        }
                    }
                }

                mainHandler.post(() -> callback.onSuccess(bundle));

            } catch (Exception e) {
                Log.e(TAG, "downloadExam failed for id " + examId, e);
                mainHandler.post(() -> callback.onError("Lỗi kết nối: " + e.getMessage()));
            }
        });
    }

    public synchronized void saveBundle(Context context, long examId, OfflineExamBundle bundle)
            throws IOException {
        File dir = examDir(context);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create directory " + dir.getAbsolutePath());
        }

        String json = serializeWithoutAnswerKeys(bundle);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

        File finalFile = bundleFile(context, examId);
        File tempFile = new File(dir, examId + ".tmp");

        if (tempFile.exists()) {
            tempFile.delete();
        }

        try {
            writeEncryptedFile(context, tempFile, bytes);
            try {
                java.nio.file.Files.move(tempFile.toPath(), finalFile.toPath(),
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                java.nio.file.Files.move(tempFile.toPath(), finalFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            if (tempFile.exists()) {
                tempFile.delete();
            }
            throw e;
        }
    }

    private String serializeWithoutAnswerKeys(OfflineExamBundle bundle) {
        JsonElement tree = gson.toJsonTree(bundle);
        if (tree != null && tree.isJsonObject()) {
            JsonObject root = tree.getAsJsonObject();
            JsonElement questionsEl = root.get("questions");
            if (questionsEl != null && questionsEl.isJsonArray()) {
                for (JsonElement qEl : questionsEl.getAsJsonArray()) {
                    if (!qEl.isJsonObject()) continue;
                    JsonObject qObj = qEl.getAsJsonObject();
                    qObj.remove("explanation");
                    qObj.remove("explanationHtml");
                    qObj.remove("correctAnswer");
                    qObj.remove("correctOptionIds");
                    JsonElement optsEl = qObj.get("options");
                    if (optsEl != null && optsEl.isJsonArray()) {
                        for (JsonElement oEl : optsEl.getAsJsonArray()) {
                            if (oEl.isJsonObject()) {
                                oEl.getAsJsonObject().remove("isCorrect");
                            }
                        }
                    }
                }
            }
        }
        return gson.toJson(tree);
    }

    public Question loadQuestion(Context context, long examId, long questionId) {
        OfflineExamBundle bundle = loadBundle(context, examId);
        if (bundle == null || bundle.getQuestions() == null) {
            return null;
        }
        for (OfflineExamBundle.QuestionBundleItem question : bundle.getQuestions()) {
            if (question.getId() != null && question.getId() == questionId) {
                return toQuestion(question);
            }
        }
        return null;
    }

    public List<Long> loadQuestionIds(Context context, long examId) {
        OfflineExamBundle bundle = loadBundle(context, examId);
        if (bundle == null || bundle.getQuestions() == null) {
            return Collections.emptyList();
        }
        List<Long> ids = new ArrayList<>();
        for (OfflineExamBundle.QuestionBundleItem question : bundle.getQuestions()) {
            if (question.getId() != null) {
                ids.add(question.getId());
            }
        }
        return ids;
    }

    public void loadQuestionIds(Context context, long examId, QuestionIdsCallback callback) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            List<Long> ids = loadQuestionIds(appCtx, examId);
            mainHandler.post(() -> callback.onResult(ids));
        });
    }

    public void loadQuestion(Context context, long examId, long questionId, QuestionCallback callback) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            Question question = loadQuestion(appCtx, examId, questionId);
            mainHandler.post(() -> callback.onResult(question));
        });
    }

    public void findDownloadedExamIds(Context context, List<Long> examIds, DownloadedIdsCallback callback) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            List<Long> downloaded = new ArrayList<>();
            for (Long id : examIds) {
                if (id != null && isDownloaded(appCtx, id)) {
                    downloaded.add(id);
                }
            }
            mainHandler.post(() -> callback.onResult(downloaded));
        });
    }

    public interface DownloadedIdsCallback {
        void onResult(List<Long> downloadedIds);
    }

    public synchronized OfflineExamBundle loadBundle(Context context, long examId) {
        File file = bundleFile(context, examId);
        if (!file.exists()) {
            return null;
        }
        try {
            byte[] decryptedBytes = readEncryptedFile(context, file);
            String json = new String(decryptedBytes, StandardCharsets.UTF_8);
            return gson.fromJson(json, OfflineExamBundle.class);
        } catch (Exception e) {
            Log.e(TAG, "loadBundle failed for id " + examId, e);
            return null;
        }
    }

    public synchronized boolean isDownloaded(Context context, long examId) {
        return bundleFile(context, examId).exists();
    }

    public synchronized boolean deleteExam(Context context, long examId) {
        File file = bundleFile(context, examId);
        boolean deleted = false;
        if (file.exists()) {
            deleted = file.delete();
        }
        File audioDir = new File(context.getFilesDir(), "offline_exams/audio/" + examId);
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
        return deleted;
    }

    public synchronized void clearDecryptedAudioCache(Context context, long examId) {
        if (context == null) return;
        File cacheDir = context.getCacheDir();
        if (cacheDir == null || !cacheDir.exists()) return;
        String prefix = "vsat_audio_" + examId + "_";
        File[] tempFiles = cacheDir.listFiles((dir, name) -> name.startsWith(prefix) && name.endsWith(".mp3"));
        if (tempFiles != null) {
            for (File f : tempFiles) {
                f.delete();
            }
        }
    }

    public void clearAllDecryptedAudioCacheAsync(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            File cacheDir = appCtx.getCacheDir();
            if (cacheDir == null || !cacheDir.exists()) return;
            File[] tempFiles = cacheDir.listFiles((dir, name) ->
                    name.startsWith("vsat_audio_") && name.endsWith(".mp3"));
            if (tempFiles != null) {
                for (File f : tempFiles) {
                    f.delete();
                }
            }
        });
    }

    public synchronized File saveEncryptedAudio(Context ctx, long examId, long groupId, byte[] plainAudioBytes)
            throws IOException {
        if (ctx == null) {
            throw new IOException("Context cannot be null");
        }
        byte[] encrypted;
        try {
            encrypted = encryptMediaBytes(plainAudioBytes, keyProvider.getKeyBytes(ctx));
        } catch (GeneralSecurityException e) {
            throw new IOException("Failed to encrypt audio with AES-GCM", e);
        }

        File targetFile = new File(ctx.getFilesDir(), "offline_exams/audio/" + examId + "/" + groupId + ".vsa");
        File parentDir = targetFile.getParentFile();
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            throw new IOException("Cannot create directory " + parentDir.getAbsolutePath());
        }

        try (FileOutputStream fos = new FileOutputStream(targetFile)) {
            fos.write(encrypted);
            fos.flush();
        }
        return targetFile;
    }

    public synchronized File getDecryptedAudioFile(Context ctx, long examId, long groupId) {
        if (ctx == null) return null;
        File audioFile = new File(ctx.getFilesDir(), "offline_exams/audio/" + examId + "/" + groupId + ".vsa");
        if (!audioFile.exists()) {
            return null;
        }

        try {
            byte[] fileBytes = readAllBytes(audioFile);
            byte[] decryptedBytes = decryptMediaBytes(fileBytes, keyProvider.getKeyBytes(ctx));
            File cacheDir = ctx.getCacheDir();
            if (cacheDir != null && !cacheDir.exists()) {
                cacheDir.mkdirs();
            }
            File tempAudioFile = new File(cacheDir, "vsat_audio_" + examId + "_" + groupId + ".mp3");
            try (FileOutputStream fos = new FileOutputStream(tempAudioFile)) {
                fos.write(decryptedBytes);
                fos.flush();
            }
            return tempAudioFile;
        } catch (Exception e) {
            Log.w(TAG, "getDecryptedAudioFile failed for exam " + examId + " group " + groupId, e);
            return null;
        }
    }

    public static String resolveAudioUrl(String audioUrl) {
        if (audioUrl == null) return null;
        String trimmed = audioUrl.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String base = com.example.v_sat_compass.data.api.ApiClient.getCurrentBaseUrl();
        if (base == null) return trimmed;
        if (trimmed.startsWith("/")) {
            int apiIdx = base.indexOf("/api/");
            String host = apiIdx != -1 ? base.substring(0, apiIdx) : base.replaceAll("/+$", "");
            return host + trimmed;
        } else {
            return base.endsWith("/") ? base + trimmed : base + "/" + trimmed;
        }
    }

    private byte[] downloadAudioBytes(String audioUrl) throws IOException {
        String resolvedUrl = resolveAudioUrl(audioUrl);
        java.net.URL url = java.net.URI.create(resolvedUrl).toURL();
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestMethod("GET");
        int responseCode = conn.getResponseCode();
        if (responseCode >= 200 && responseCode < 300) {
            try (java.io.InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int read;
                while ((read = in.read(buf)) != -1) {
                    out.write(buf, 0, read);
                }
                return out.toByteArray();
            }
        } else {
            throw new IOException("HTTP error " + responseCode + " while fetching " + resolvedUrl);
        }
    }

    public void delete(Context context, long examId, Runnable callback) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            deleteExam(appCtx, examId);
            if (callback != null) {
                mainHandler.post(callback::run);
            }
        });
    }

    public void listDownloaded(Context context, ListDownloadedCallback callback) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            List<DownloadedExam> result = new ArrayList<>();
            long totalBytes = 0;
            File dir = examDir(appCtx);
            if (dir.exists()) {
                File[] files = dir.listFiles((d, name) -> name.endsWith(FILE_EXTENSION));
                if (files != null) {
                    for (File file : files) {
                        try {
                            String nameWithoutExt = file.getName().replace(FILE_EXTENSION, "");
                            long examId = Long.parseLong(nameWithoutExt);
                            OfflineExamBundle bundle = loadBundle(appCtx, examId);
                            if (bundle != null) {
                                totalBytes += file.length();
                                result.add(new DownloadedExam(
                                        examId,
                                        bundle.getTitle() != null ? bundle.getTitle() : "Đề thi #" + examId,
                                        bundle.getQuestionCount() != null ? bundle.getQuestionCount() : 0,
                                        bundle.getDurationMinutes() != null ? bundle.getDurationMinutes() : 0,
                                        file.length()));
                            }
                        } catch (Exception ignored) {}
                    }
                }
            }
            final long finalBytes = totalBytes;
            mainHandler.post(() -> callback.onLoaded(result, finalBytes));
        });
    }

    public static byte[] encryptMediaBytes(byte[] data) throws IOException, GeneralSecurityException {
        return encryptMediaBytes(data, EPHEMERAL_IN_MEMORY_KEY);
    }

    public static byte[] decryptMediaBytes(byte[] encryptedBytes) throws IOException, GeneralSecurityException {
        return decryptMediaBytes(encryptedBytes, EPHEMERAL_IN_MEMORY_KEY);
    }

    public static byte[] encryptMediaBytes(byte[] data, byte[] keyBytes) throws IOException, GeneralSecurityException {
        if (data == null) return new byte[0];
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        SecretKeySpec keySpec = new SecretKeySpec(keyBytes, "AES");
        GCMParameterSpec gcmSpec = new GCMParameterSpec(128, iv);
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec);

        byte[] cipherText = cipher.doFinal(data);

        byte[] result = new byte[MAGIC_HEADER.length + iv.length + cipherText.length];
        System.arraycopy(MAGIC_HEADER, 0, result, 0, MAGIC_HEADER.length);
        System.arraycopy(iv, 0, result, MAGIC_HEADER.length, iv.length);
        System.arraycopy(cipherText, 0, result, MAGIC_HEADER.length + iv.length, cipherText.length);
        return result;
    }

    public static byte[] decryptMediaBytes(byte[] encryptedBytes, byte[] keyBytes)
            throws IOException, GeneralSecurityException {
        if (encryptedBytes == null || encryptedBytes.length == 0) return new byte[0];

        if (!startsWith(encryptedBytes, MAGIC_HEADER)) {
            throw new IOException("Invalid media bundle: missing VSAT\\x02 magic header");
        }
        if (encryptedBytes.length < MAGIC_HEADER.length + 12 + 16) {
            throw new IOException("Corrupted AES-GCM bundle: truncated file (< 33 bytes)");
        }

        byte[] iv = new byte[12];
        System.arraycopy(encryptedBytes, MAGIC_HEADER.length, iv, 0, 12);
        int cipherOffset = MAGIC_HEADER.length + 12;
        int cipherLen = encryptedBytes.length - cipherOffset;

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        SecretKeySpec keySpec = new SecretKeySpec(keyBytes, "AES");
        GCMParameterSpec gcmSpec = new GCMParameterSpec(128, iv);
        cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec);

        return cipher.doFinal(encryptedBytes, cipherOffset, cipherLen);
    }

    public byte[] encryptMedia(byte[] data) throws IOException, GeneralSecurityException {
        return encryptMediaBytes(data);
    }

    public byte[] decryptMedia(byte[] encryptedBytes) throws IOException, GeneralSecurityException {
        return decryptMediaBytes(encryptedBytes);
    }

    private void writeEncryptedFile(Context context, File file, byte[] data) throws IOException {
        try {
            byte[] encrypted = encryptMediaBytes(data, keyProvider.getKeyBytes(context));
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(encrypted);
                fos.flush();
            }
        } catch (GeneralSecurityException e) {
            throw new IOException("Failed to encrypt bundle with AES-GCM", e);
        }
    }

    private byte[] readEncryptedFile(Context context, File file) throws IOException {
        byte[] fileBytes = readAllBytes(file);
        if (!startsWith(fileBytes, MAGIC_HEADER)) {
            throw new IOException("Unsupported or legacy unencrypted bundle format");
        }
        try {
            return decryptMediaBytes(fileBytes, keyProvider.getKeyBytes(context));
        } catch (GeneralSecurityException e) {
            throw new IOException("Failed to decrypt AES-GCM bundle: auth tag verification failed", e);
        }
    }

    private static byte[] readAllBytes(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = fis.read(buf)) != -1) {
                bos.write(buf, 0, read);
            }
            return bos.toByteArray();
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) return false;
        }
        return true;
    }

    public File bundleFile(Context context, long examId) {
        return new File(examDir(context), examId + FILE_EXTENSION);
    }

    private Question toQuestion(OfflineExamBundle.QuestionBundleItem source) {
        JsonObject json = new JsonObject();
        json.addProperty("id", source.getId());
        json.addProperty("question_code", source.getQuestionCode());
        json.addProperty("question_text", source.getQuestionText());
        if (source.getImageUrl() != null) { json.addProperty("image_url", source.getImageUrl()); }
        json.addProperty("question_type", source.getQuestionType());
        if (source.getMaxRawScore() != null) { json.addProperty("max_raw_score", source.getMaxRawScore()); }
        if (source.getQuestionGroupId() != null) { json.addProperty("question_group_id", source.getQuestionGroupId()); }
        if (source.getQuestionGroup() != null) { json.add("question_group", gson.toJsonTree(source.getQuestionGroup())); }
        if (source.getMatchingChoices() != null) { json.add("matching_choices", gson.toJsonTree(source.getMatchingChoices())); }
        JsonArray options = new JsonArray();
        if (source.getOptions() != null) {
            for (OfflineExamBundle.OptionBundleItem option : source.getOptions()) {
                JsonObject opt = new JsonObject();
                opt.addProperty("id", option.getId());
                opt.addProperty("option_label", option.getOptionLabel());
                opt.addProperty("option_text", option.getOptionText());
                if (option.getImageUrl() != null) { opt.addProperty("image_url", option.getImageUrl()); }
                opt.addProperty("display_order", option.getDisplayOrder());
                options.add(opt);
            }
        }
        json.add("options", options);
        return gson.fromJson(json, Question.class);
    }

    private File examDir(Context context) {
        return new File(context.getFilesDir(), DIR_NAME);
    }

    public static class DownloadedExam {
        public final long examId;
        public final String title;
        public final int questionCount;
        public final int durationMinutes;
        public final long sizeBytes;

        public DownloadedExam(long examId, String title, int questionCount, int durationMinutes, long sizeBytes) {
            this.examId = examId;
            this.title = title;
            this.questionCount = questionCount;
            this.durationMinutes = durationMinutes;
            this.sizeBytes = sizeBytes;
        }
    }
}
