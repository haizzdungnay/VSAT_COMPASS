package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.ExamApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.OfflineExamBundle;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.util.SharedGson;
import com.google.gson.Gson;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

/**
 * Repository for offline encrypted exam bundles.
 * Uses AES-256-GCM ({@code AES/GCM/NoPadding}) with a random per-device key protected by
 * Android Keystore (EncryptedSharedPreferences).
 */
public class OfflineExamRepository {

    private static final String TAG = "OfflineExamRepo";
    private static final String DIR_NAME = "offline_exams";
    private static final String FILE_EXTENSION = ".vsat";
    private static final String PREF_OFFLINE_AES_KEY = "offline_bundle_aes_key_v2";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";

    private static final byte[] MAGIC_HEADER = new byte[]{'V', 'S', 'A', 'T', 0x02};
    private static final byte[] EPHEMERAL_IN_MEMORY_KEY = OfflineCryptoHelper.generateRandomKeyBytes();

    private static volatile OfflineExamRepository instance;

    private final ExecutorService executor;
    private final Handler mainHandler;
    private final Gson gson;
    private final KeyProvider keyProvider;
    private final OfflineAudioStorage audioStorage;

    public interface KeyProvider {
        byte[] getKeyBytes(Context context);
    }

    public interface DownloadCallback {
        void onSuccess(OfflineExamBundle bundle);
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

    public interface DownloadedIdsCallback {
        void onResult(List<Long> downloadedIds);
    }

    OfflineExamRepository(ExecutorService executor, Handler mainHandler, Gson gson) {
        this(executor, mainHandler, gson, defaultKeyProvider());
    }

    OfflineExamRepository(ExecutorService executor, Handler mainHandler, Gson gson, KeyProvider keyProvider) {
        this.executor = executor;
        this.mainHandler = mainHandler;
        this.gson = gson != null ? gson : SharedGson.get();
        this.keyProvider = keyProvider != null ? keyProvider : defaultKeyProvider();
        this.audioStorage = new OfflineAudioStorage(MAGIC_HEADER);
    }

    private static KeyProvider defaultKeyProvider() {
        return context -> OfflineCryptoHelper.loadOrCreateAesKey(context, PREF_OFFLINE_AES_KEY);
    }

    public static OfflineExamRepository getInstance() {
        if (instance == null) {
            synchronized (OfflineExamRepository.class) {
                if (instance == null) {
                    instance = new OfflineExamRepository(
                            Executors.newSingleThreadExecutor(),
                            new Handler(Looper.getMainLooper()),
                            SharedGson.get(),
                            defaultKeyProvider()
                    );
                }
            }
        }
        return instance;
    }

    public void downloadExam(Context context, long examId, DownloadCallback callback) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            try {
                ExamApi api = ApiClient.getClient().create(ExamApi.class);
                Response<ApiResponse<OfflineExamBundle>> response = api.downloadExamBundle(examId).execute();
                if (!response.isSuccessful() || response.body() == null || response.body().getData() == null) {
                    String err = ApiErrorParser.extractMessage(
                            response, "Lỗi tải đề thi (HTTP " + response.code() + ")");
                    mainHandler.post(() -> callback.onError(err));
                    return;
                }
                OfflineExamBundle bundle = response.body().getData();
                saveBundle(appCtx, examId, bundle);
                audioStorage.downloadBundleAudios(appCtx, examId, bundle, keyProvider.getKeyBytes(appCtx));
                mainHandler.post(() -> callback.onSuccess(bundle));
            } catch (Exception e) {
                Log.e(TAG, "downloadExam failed for id " + examId, e);
                mainHandler.post(() -> callback.onError("Lỗi kết nối: " + e.getMessage()));
            }
        });
    }

    public synchronized void saveBundle(Context context, long examId, OfflineExamBundle bundle) throws IOException {
        byte[] plainBytes = OfflineBundleSanitizer.serializeWithoutAnswerKeys(bundle, gson)
                .getBytes(StandardCharsets.UTF_8);
        try {
            byte[] encrypted = encryptMediaBytes(plainBytes, keyProvider.getKeyBytes(context));
            OfflineCryptoHelper.writeAtomically(bundleFile(context, examId), encrypted);
        } catch (GeneralSecurityException e) {
            throw new IOException("Failed to encrypt bundle with " + AES_GCM_TRANSFORMATION, e);
        }
    }

    public Question loadQuestion(Context context, long examId, long questionId) {
        return OfflineBundleSanitizer.findQuestion(loadBundle(context, examId), questionId);
    }

    public List<Long> loadQuestionIds(Context context, long examId) {
        return OfflineBundleSanitizer.extractQuestionIds(loadBundle(context, examId));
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

    public synchronized OfflineExamBundle loadBundle(Context context, long examId) {
        File file = bundleFile(context, examId);
        if (!file.exists()) {
            return null;
        }
        try {
            byte[] decryptedBytes = decryptMediaBytes(
                    OfflineCryptoHelper.readAllBytes(file), keyProvider.getKeyBytes(context));
            return gson.fromJson(new String(decryptedBytes, StandardCharsets.UTF_8), OfflineExamBundle.class);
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
        boolean deleted = file.exists() && file.delete();
        audioStorage.deleteExamAudio(context, examId);
        return deleted;
    }

    public synchronized void clearDecryptedAudioCache(Context context, long examId) {
        audioStorage.clearDecryptedAudioCache(context, examId);
    }

    public void clearAllDecryptedAudioCacheAsync(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> audioStorage.clearAllDecryptedAudioCache(appCtx));
    }

    public synchronized File saveEncryptedAudio(Context ctx, long examId, long groupId, byte[] plainAudioBytes)
            throws IOException {
        if (ctx == null) {
            throw new IOException("Context cannot be null");
        }
        return audioStorage.saveEncryptedAudio(ctx, examId, groupId, plainAudioBytes, keyProvider.getKeyBytes(ctx));
    }

    public synchronized File getDecryptedAudioFile(Context ctx, long examId, long groupId) {
        if (ctx == null) {
            return null;
        }
        return audioStorage.getDecryptedAudioFile(ctx, examId, groupId, keyProvider.getKeyBytes(ctx));
    }

    public static String resolveAudioUrl(String audioUrl) {
        return OfflineAudioStorage.resolveAudioUrl(audioUrl);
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
            File[] files = dir.exists() ? dir.listFiles((d, name) -> name.endsWith(FILE_EXTENSION)) : null;
            if (files != null) {
                for (File file : files) {
                    try {
                        long examId = Long.parseLong(file.getName().replace(FILE_EXTENSION, ""));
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
                    } catch (Exception e) {
                        Log.w(TAG, "Skipping unreadable offline bundle " + file.getName(), e);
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
        return OfflineCryptoHelper.encrypt(data, keyBytes, MAGIC_HEADER);
    }

    public static byte[] decryptMediaBytes(byte[] encryptedBytes, byte[] keyBytes)
            throws IOException, GeneralSecurityException {
        return OfflineCryptoHelper.decrypt(encryptedBytes, keyBytes, MAGIC_HEADER);
    }

    public File bundleFile(Context context, long examId) {
        return new File(examDir(context), examId + FILE_EXTENSION);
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
