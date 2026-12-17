package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.Keep;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.ExamApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.ClientSubmitRequest;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.sync.OfflineExamSyncWorker;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.SecurePreferencesHelper;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import retrofit2.Response;

public class OfflineExamSyncRepository {
    private static final String TAG = "OfflineExamSyncRepository";
    private static final String QUEUE_FILE = "offline_exam_result_queue.json";
    private static final String QUEUE_FILE_TMP = "offline_exam_result_queue.json.tmp";

    private static OfflineExamSyncRepository instance;

    private static final String DEAD_LETTER_QUEUE_FILE = "offline_exam_dead_letter_queue.json";
    private static final String DEAD_LETTER_QUEUE_FILE_TMP = "offline_exam_dead_letter_queue.json.tmp";

    private static final byte[] QUEUE_MAGIC_HEADER = new byte[]{'V', 'S', 'A', 'T', 'Q', '1'};
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int AES_KEY_SIZE_BYTES = 32;
    private static final String PREF_OFFLINE_SYNC_AES_KEY = "offline_sync_aes_key_v1";

    public interface KeyProvider {
        byte[] getKeyBytes(Context context);
    }

    private static final class KeystorePrefsKeyProvider implements KeyProvider {
        @Override
        public synchronized byte[] getKeyBytes(Context context) {
            SharedPreferences prefs = SecurePreferencesHelper.getPrefs(context);
            String encoded = prefs.getString(PREF_OFFLINE_SYNC_AES_KEY, null);
            if (encoded != null && !encoded.isEmpty()) {
                byte[] decoded = Base64.getDecoder().decode(encoded);
                if (decoded.length == 16 || decoded.length == 32) {
                    return decoded;
                }
            }
            byte[] newKey = new byte[AES_KEY_SIZE_BYTES];
            new SecureRandom().nextBytes(newKey);
            prefs.edit()
                    .putString(PREF_OFFLINE_SYNC_AES_KEY, Base64.getEncoder().encodeToString(newKey))
                    .apply();
            return newKey;
        }
    }

    private final ExamApi examApi;
    private final KeyProvider keyProvider;
    private final Gson gson = new Gson();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService syncExecutor = Executors.newSingleThreadExecutor();
    private final Object fileLock = new Object();
    private final Object syncLock = new Object();

    public OfflineExamSyncRepository() {
        this(ApiClient.getClient().create(ExamApi.class), new KeystorePrefsKeyProvider());
    }

    public OfflineExamSyncRepository(ExamApi examApi) {
        this(examApi, new KeystorePrefsKeyProvider());
    }

    OfflineExamSyncRepository(ExamApi examApi, KeyProvider keyProvider) {
        this.examApi = examApi;
        this.keyProvider = keyProvider != null ? keyProvider : new KeystorePrefsKeyProvider();
    }

    public static synchronized OfflineExamSyncRepository getInstance() {
        if (instance == null) {
            instance = new OfflineExamSyncRepository();
        }
        return instance;
    }

    public void enqueueResult(Context context, QueueItem item) {
        Context appCtx = context.getApplicationContext();
        executor.execute(() -> {
            synchronized (fileLock) {
                List<QueueItem> queue = loadQueueSync(appCtx);
                queue.add(item);
                saveQueueSync(appCtx, queue);
            }
            syncPending(appCtx);
            OfflineExamSyncWorker.scheduleSync(appCtx);
        });
    }

    public void syncPending(Context context) {
        Context appCtx = context.getApplicationContext();
        syncExecutor.execute(() -> syncPendingSync(appCtx));
    }

    public boolean syncPendingSync(Context context) {
        Context appCtx = context.getApplicationContext();
        if (!NetworkUtils.isOnline(appCtx)) {
            return false;
        }

        synchronized (syncLock) {
            java.util.Set<String> processedAttemptIds = new java.util.HashSet<>();
            while (true) {
                QueueItem itemToSync = null;
                synchronized (fileLock) {
                    List<QueueItem> queue = loadQueueSync(appCtx);
                    for (QueueItem item : queue) {
                        if (item.localAttemptId != null && !processedAttemptIds.contains(item.localAttemptId)) {
                            itemToSync = item;
                            break;
                        }
                    }
                }
                if (itemToSync == null) {
                    break;
                }

                processedAttemptIds.add(itemToSync.localAttemptId);
                SyncResult result = syncOne(appCtx, itemToSync);

                synchronized (fileLock) {
                    List<QueueItem> queue = loadQueueSync(appCtx);
                    int targetIdx = -1;
                    for (int i = 0; i < queue.size(); i++) {
                        if (java.util.Objects.equals(queue.get(i).localAttemptId, itemToSync.localAttemptId)) {
                            targetIdx = i;
                            break;
                        }
                    }
                    if (targetIdx != -1) {
                        if (result.synced) {
                            queue.remove(targetIdx);
                            saveQueueSync(appCtx, queue);
                        } else if (result.startFailed404) {
                            queue.get(targetIdx).resetAttempts++;
                            if (queue.get(targetIdx).resetAttempts >= 5) {
                                boolean moved = moveToDeadLetterSync(appCtx, queue.get(targetIdx), "Exam unlisted after 5 attempts: HTTP 404");
                                if (moved) {
                                    queue.remove(targetIdx);
                                    saveQueueSync(appCtx, queue);
                                    continue;
                                }
                            }
                            saveQueueSync(appCtx, queue);
                        } else if (result.resetSessionId) {
                            queue.get(targetIdx).resetAttempts++;
                            if (queue.get(targetIdx).resetAttempts >= 5) {
                                boolean moved = moveToDeadLetterSync(appCtx, queue.get(targetIdx), "Exceeded 5 session resets on 404");
                                if (moved) {
                                    queue.remove(targetIdx);
                                    saveQueueSync(appCtx, queue);
                                    continue;
                                }
                            } else {
                                queue.get(targetIdx).remoteSessionId = null;
                            }
                            saveQueueSync(appCtx, queue);
                        } else if (result.remoteSessionId != null && !result.remoteSessionId.equals(queue.get(targetIdx).remoteSessionId)) {
                            queue.get(targetIdx).remoteSessionId = result.remoteSessionId;
                            saveQueueSync(appCtx, queue);
                            // Immediate submit retry by removing from processedAttemptIds
                            processedAttemptIds.remove(itemToSync.localAttemptId);
                        }
                    }
                }
            }

            synchronized (fileLock) {
                return loadQueueSync(appCtx).isEmpty();
            }
        }
    }

    private SyncResult syncOne(Context context, QueueItem item) {
        try {
            Long remoteSessionId = item.remoteSessionId;
            if (remoteSessionId == null) {
                Map<String, Long> body = new HashMap<>();
                body.put("examId", item.examId);
                Response<ApiResponse<ExamSession>> startResponse = examApi.startSession(body).execute();
                if (!startResponse.isSuccessful()) {
                    int code = startResponse.code();
                    if (code == 404) {
                        return SyncResult.startFailed404();
                    }
                    if (isUnrecoverableClientError(code)) {
                        boolean moved = moveToDeadLetterSync(context, item, "startSession HTTP " + code);
                        return moved ? SyncResult.synced() : SyncResult.pending(null);
                    }
                    // 401 Unauthorized, 403 Forbidden, 408, 429, 5xx MUST remain pending to avoid offline data loss
                    return SyncResult.pending(null);
                }
                if (startResponse.body() == null || !startResponse.body().isSuccess()
                        || startResponse.body().getData() == null
                        || startResponse.body().getData().getId() == null) {
                    return SyncResult.pending(null);
                }
                remoteSessionId = startResponse.body().getData().getId();
            }

            ClientSubmitRequest request = new ClientSubmitRequest(
                    item.score,
                    item.correctCount,
                    item.totalQuestions,
                    item.timeSpentSeconds,
                    toClientAnswers(item.answers));
            Response<ApiResponse<ExamSession>> submitResponse = examApi
                    .submitClientResult(remoteSessionId, request)
                    .execute();
            int submitCode = submitResponse.code();
            if (submitResponse.isSuccessful() || submitCode == 409) {
                return SyncResult.synced();
            }
            if (submitCode == 404) {
                // Session expired or invalidated on server -> reset remoteSessionId in queue so next attempt creates a fresh session
                Log.w(TAG, "Remote session " + remoteSessionId + " expired/not found (404), resetting session id for attempt " + item.localAttemptId);
                return SyncResult.resetSession();
            }
            if (isUnrecoverableClientError(submitCode)) {
                boolean moved = moveToDeadLetterSync(context, item, "submitResult HTTP " + submitCode);
                return moved ? SyncResult.synced() : SyncResult.pending(remoteSessionId);
            }
            return SyncResult.pending(remoteSessionId);
        } catch (IOException e) {
            Log.w(TAG, "syncOne network/io failed", e);
            return SyncResult.pending(item.remoteSessionId);
        }
    }

    boolean moveToDeadLetterSync(Context context, QueueItem item, String reason) {
        Log.e(TAG, "Moving offline attempt " + item.localAttemptId + " to dead-letter queue: " + reason);
        synchronized (fileLock) {
            List<QueueItem> dlq = loadDeadLetterSync(context);
            for (QueueItem existing : dlq) {
                if (java.util.Objects.equals(existing.localAttemptId, item.localAttemptId)) {
                    return true; // Already recorded in DLQ, deduplicated
                }
            }
            dlq.add(item);
            return saveDeadLetterSync(context, dlq);
        }
    }

    public List<QueueItem> loadDeadLetterSync(Context context) {
        File file = new File(context.getFilesDir(), DEAD_LETTER_QUEUE_FILE);
        if (!file.exists()) return new ArrayList<>();
        try {
            String json = readQueuePayloadJson(context, file);
            Type type = new TypeToken<List<QueueItem>>() {}.getType();
            List<QueueItem> queue = gson.fromJson(json, type);
            return queue != null ? queue : new ArrayList<>();
        } catch (IOException | GeneralSecurityException | com.google.gson.JsonSyntaxException e) {
            Log.w(TAG, "loadDeadLetterSync failed", e);
            return new ArrayList<>();
        }
    }

    private boolean saveDeadLetterSync(Context context, List<QueueItem> queue) {
        File tmp = new File(context.getFilesDir(), DEAD_LETTER_QUEUE_FILE_TMP);
        File target = new File(context.getFilesDir(), DEAD_LETTER_QUEUE_FILE);
        try {
            writeEncryptedQueueFile(context, tmp, gson.toJson(queue));
        } catch (IOException | GeneralSecurityException e) {
            Log.e(TAG, "saveDeadLetterSync write failed", e);
            return false;
        }
        try {
            java.nio.file.Files.move(tmp.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            try {
                java.nio.file.Files.move(tmp.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException ex) {
                Log.e(TAG, "saveDeadLetterSync move failed", ex);
                return false;
            }
        } catch (IOException e) {
            Log.e(TAG, "saveDeadLetterSync move failed", e);
            return false;
        }
    }

    /**
     * True for unrecoverable 4xx client errors (all 4xx except 401, 403, 408, 429).
     * 404 and 409 are handled in syncOne before this check.
     */
    boolean isUnrecoverableClientError(int code) {
        return code >= 400 && code < 500
                && code != 401 && code != 403 && code != 408 && code != 429;
    }

    private List<ClientSubmitRequest.AnswerItem> toClientAnswers(List<Answer> answers) {
        List<ClientSubmitRequest.AnswerItem> result = new ArrayList<>();
        if (answers == null) return result;
        for (Answer answer : answers) {
            result.add(new ClientSubmitRequest.AnswerItem(
                    answer.questionId,
                    answer.selectedOptionId,
                    answer.questionOrder,
                    answer.bookmarked,
                    answer.answerPayload));
        }
        return result;
    }

    List<QueueItem> loadQueueSync(Context context) {
        File file = new File(context.getFilesDir(), QUEUE_FILE);
        if (!file.exists()) return new ArrayList<>();
        try {
            String json = readQueuePayloadJson(context, file);
            Type type = new TypeToken<List<QueueItem>>() {}.getType();
            List<QueueItem> queue = gson.fromJson(json, type);
            return queue != null ? queue : new ArrayList<>();
        } catch (IOException | GeneralSecurityException | com.google.gson.JsonSyntaxException e) {
            Log.e(TAG, "loadQueueSync failed, quarantining corrupt queue file", e);
            quarantineCorruptQueueFile(context, file);
            return new ArrayList<>();
        }
    }

    private void quarantineCorruptQueueFile(Context context, File file) {
        if (file == null || !file.exists()) return;
        File quarantine = new File(context.getFilesDir(),
                QUEUE_FILE + ".corrupt-" + System.currentTimeMillis());
        try {
            java.nio.file.Files.move(file.toPath(), quarantine.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Log.e(TAG, "Quarantined corrupt queue file to " + quarantine.getName());
        } catch (IOException moveEx) {
            Log.e(TAG, "Failed to quarantine corrupt queue file " + file.getName(), moveEx);
        }
    }

    private boolean saveQueueSync(Context context, List<QueueItem> queue) {
        File tmp = new File(context.getFilesDir(), QUEUE_FILE_TMP);
        File target = new File(context.getFilesDir(), QUEUE_FILE);
        try {
            writeEncryptedQueueFile(context, tmp, gson.toJson(queue));
        } catch (IOException | GeneralSecurityException e) {
            Log.e(TAG, "saveQueueSync write failed", e);
            return false;
        }
        try {
            java.nio.file.Files.move(tmp.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            try {
                java.nio.file.Files.move(tmp.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException ex) {
                Log.e(TAG, "saveQueueSync move failed", ex);
                return false;
            }
        } catch (IOException e) {
            Log.e(TAG, "saveQueueSync move failed", e);
            return false;
        }
    }

    private void writeEncryptedQueueFile(Context context, File target, String json)
            throws IOException, GeneralSecurityException {
        byte[] plainBytes = json.getBytes(StandardCharsets.UTF_8);
        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        new SecureRandom().nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,
                new SecretKeySpec(keyProvider.getKeyBytes(context), "AES"),
                new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] cipherBytes = cipher.doFinal(plainBytes);

        try (FileOutputStream fos = new FileOutputStream(target)) {
            fos.write(QUEUE_MAGIC_HEADER);
            fos.write(iv);
            fos.write(cipherBytes);
            fos.flush();
            fos.getFD().sync();
        }
    }

    private String readQueuePayloadJson(Context context, File file)
            throws IOException, GeneralSecurityException {
        byte[] raw = java.nio.file.Files.readAllBytes(file.toPath());
        if (hasMagicHeader(raw)) {
            if (raw.length <= QUEUE_MAGIC_HEADER.length + GCM_IV_LENGTH_BYTES) {
                throw new GeneralSecurityException("Truncated encrypted queue file");
            }
            int ivStart = QUEUE_MAGIC_HEADER.length;
            int cipherStart = ivStart + GCM_IV_LENGTH_BYTES;
            byte[] iv = Arrays.copyOfRange(raw, ivStart, cipherStart);
            byte[] cipherBytes = Arrays.copyOfRange(raw, cipherStart, raw.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(keyProvider.getKeyBytes(context), "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(cipherBytes);
            return new String(plain, StandardCharsets.UTF_8);
        }
        // Backward-compatible read for legacy unencrypted JSON files (migrated on next save)
        return new String(raw, StandardCharsets.UTF_8);
    }

    private static boolean hasMagicHeader(byte[] raw) {
        if (raw == null || raw.length < QUEUE_MAGIC_HEADER.length) {
            return false;
        }
        for (int i = 0; i < QUEUE_MAGIC_HEADER.length; i++) {
            if (raw[i] != QUEUE_MAGIC_HEADER[i]) {
                return false;
            }
        }
        return true;
    }

    public static QueueItem item(
            long examId,
            Double score,
            Integer correctCount,
            int totalQuestions,
            int timeSpentSeconds,
            List<Answer> answers
    ) {
        QueueItem item = new QueueItem();
        item.localAttemptId = System.currentTimeMillis() + "-" + examId;
        item.examId = examId;
        item.score = score;
        item.correctCount = correctCount;
        item.totalQuestions = totalQuestions;
        item.timeSpentSeconds = timeSpentSeconds;
        item.answers = answers;
        return item;
    }

    public static Answer answer(long questionId, Long selectedOptionId, Integer questionOrder, boolean bookmarked) {
        return answer(questionId, selectedOptionId, questionOrder, bookmarked, null);
    }

    public static Answer answer(
            long questionId,
            Long selectedOptionId,
            Integer questionOrder,
            boolean bookmarked,
            Map<String, Object> answerPayload
    ) {
        Answer answer = new Answer();
        answer.questionId = questionId;
        answer.selectedOptionId = selectedOptionId;
        answer.questionOrder = questionOrder;
        answer.bookmarked = bookmarked;
        answer.answerPayload = answerPayload;
        return answer;
    }

    @Keep
    public static class QueueItem {
        @SerializedName("localAttemptId")
        String localAttemptId;
        @SerializedName("remoteSessionId")
        Long remoteSessionId;
        @SerializedName("examId")
        long examId;
        @SerializedName("score")
        Double score;
        @SerializedName("correctCount")
        Integer correctCount;
        @SerializedName("totalQuestions")
        int totalQuestions;
        @SerializedName("timeSpentSeconds")
        int timeSpentSeconds;
        @SerializedName("resetAttempts")
        int resetAttempts;
        @SerializedName("answers")
        List<Answer> answers;
    }

    @Keep
    public static class Answer {
        @SerializedName("questionId")
        long questionId;
        @SerializedName("selectedOptionId")
        Long selectedOptionId;
        @SerializedName("questionOrder")
        Integer questionOrder;
        @SerializedName("bookmarked")
        boolean bookmarked;
        @SerializedName("answerPayload")
        Map<String, Object> answerPayload;
    }

    private static class SyncResult {
        final boolean synced;
        final Long remoteSessionId;
        final boolean resetSessionId;
        final boolean startFailed404;

        private SyncResult(boolean synced, Long remoteSessionId, boolean resetSessionId, boolean startFailed404) {
            this.synced = synced;
            this.remoteSessionId = remoteSessionId;
            this.resetSessionId = resetSessionId;
            this.startFailed404 = startFailed404;
        }

        static SyncResult synced() { return new SyncResult(true, null, false, false); }
        static SyncResult pending(Long remoteSessionId) { return new SyncResult(false, remoteSessionId, false, false); }
        static SyncResult resetSession() { return new SyncResult(false, null, true, false); }
        static SyncResult startFailed404() { return new SyncResult(false, null, false, true); }
    }
}
