package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Keep;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.ExamApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.ClientSubmitRequest;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.repository.OfflineSyncPolicy.StartDecision;
import com.example.v_sat_compass.data.repository.OfflineSyncPolicy.SubmitDecision;
import com.example.v_sat_compass.data.repository.OfflineSyncPolicy.SyncOutcome;
import com.example.v_sat_compass.sync.OfflineExamSyncWorker;
import com.example.v_sat_compass.util.NetworkUtils;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

public class OfflineExamSyncRepository {
    private static final String TAG = "OfflineExamSyncRepository";
    private static final String QUEUE_FILE = "offline_exam_result_queue.json";
    private static final String DEAD_LETTER_QUEUE_FILE = "offline_exam_dead_letter_queue.json";
    private static final String PREF_OFFLINE_SYNC_AES_KEY = "offline_sync_aes_key_v1";
    private static final byte[] QUEUE_MAGIC_HEADER = new byte[]{'V', 'S', 'A', 'T', 'Q', '1'};
    private static final Type QUEUE_LIST_TYPE = new TypeToken<List<QueueItem>>() {}.getType();

    private static OfflineExamSyncRepository instance;

    public interface KeyProvider {
        byte[] getKeyBytes(Context context);
    }

    private final ExamApi examApi;
    private final KeyProvider keyProvider;
    private final EncryptedQueueFileStore queueStore =
            new EncryptedQueueFileStore(QUEUE_FILE, QUEUE_MAGIC_HEADER, true);
    private final EncryptedQueueFileStore deadLetterStore =
            new EncryptedQueueFileStore(DEAD_LETTER_QUEUE_FILE, QUEUE_MAGIC_HEADER, false);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService syncExecutor = Executors.newSingleThreadExecutor();
    private final Object fileLock = new Object();
    private final Object syncLock = new Object();

    public OfflineExamSyncRepository() {
        this(ApiClient.getClient().create(ExamApi.class), defaultKeyProvider());
    }

    public OfflineExamSyncRepository(ExamApi examApi) {
        this(examApi, defaultKeyProvider());
    }

    OfflineExamSyncRepository(ExamApi examApi, KeyProvider keyProvider) {
        this.examApi = examApi;
        this.keyProvider = keyProvider != null ? keyProvider : defaultKeyProvider();
    }

    private static KeyProvider defaultKeyProvider() {
        return context -> OfflineCryptoHelper.loadOrCreateAesKey(context, PREF_OFFLINE_SYNC_AES_KEY);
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
                queueStore.saveList(appCtx, keyProvider.getKeyBytes(appCtx), queue);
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
            Set<String> processedIds = new HashSet<>();
            QueueItem next;
            while ((next = findNextPendingItem(appCtx, processedIds)) != null) {
                processedIds.add(next.localAttemptId);
                applySyncOutcome(appCtx, next, syncOne(appCtx, next), processedIds);
            }
            synchronized (fileLock) {
                return loadQueueSync(appCtx).isEmpty();
            }
        }
    }

    private QueueItem findNextPendingItem(Context appCtx, Set<String> processedIds) {
        synchronized (fileLock) {
            for (QueueItem item : loadQueueSync(appCtx)) {
                if (item.localAttemptId != null && !processedIds.contains(item.localAttemptId)) return item;
            }
            return null;
        }
    }

    private void applySyncOutcome(Context appCtx, QueueItem item, SyncOutcome outcome, Set<String> processedIds) {
        synchronized (fileLock) {
            List<QueueItem> queue = loadQueueSync(appCtx);
            int idx = -1;
            for (int i = 0; i < queue.size() && idx == -1; i++) {
                if (Objects.equals(queue.get(i).localAttemptId, item.localAttemptId)) idx = i;
            }
            if (idx == -1) return;

            QueueItem target = queue.get(idx);
            if (outcome.synced) {
                queue.remove(idx);
            } else if (outcome.isRetryableNotFound()) {
                target.resetAttempts++;
                if (OfflineSyncPolicy.shouldMoveToDeadLetter(target.resetAttempts)) {
                    if (moveToDeadLetterSync(appCtx, target, outcome.deadLetterReason())) queue.remove(idx);
                } else if (outcome.resetSessionId) {
                    target.remoteSessionId = null;
                }
            } else if (outcome.remoteSessionId != null && !outcome.remoteSessionId.equals(target.remoteSessionId)) {
                target.remoteSessionId = outcome.remoteSessionId;
                processedIds.remove(item.localAttemptId);
            }
            queueStore.saveList(appCtx, keyProvider.getKeyBytes(appCtx), queue);
        }
    }

    private SyncOutcome syncOne(Context context, QueueItem item) {
        try {
            Long remoteSessionId = item.remoteSessionId;
            if (remoteSessionId == null) {
                Response<ApiResponse<ExamSession>> startResp = examApi
                        .startSession(Collections.singletonMap("examId", item.examId)).execute();
                if (!startResp.isSuccessful()) {
                    StartDecision decision = OfflineSyncPolicy.classifyStartFailure(startResp.code());
                    if (decision == StartDecision.START_FAILED_404) return SyncOutcome.startFailed404();
                    if (decision == StartDecision.DEAD_LETTER) {
                        return deadLetterOrPending(context, item, "startSession HTTP " + startResp.code(), null);
                    }
                    return SyncOutcome.pending(null);
                }
                if (startResp.body() == null || !startResp.body().isSuccess()
                        || startResp.body().getData() == null || startResp.body().getData().getId() == null) {
                    return SyncOutcome.pending(null);
                }
                remoteSessionId = startResp.body().getData().getId();
            }

            ClientSubmitRequest request = new ClientSubmitRequest(
                    item.score, item.correctCount, item.totalQuestions,
                    item.timeSpentSeconds, toClientAnswers(item.answers));
            Response<ApiResponse<ExamSession>> submitResp =
                    examApi.submitClientResult(remoteSessionId, request).execute();
            SubmitDecision decision = OfflineSyncPolicy.classifySubmitResponse(
                    submitResp.isSuccessful(), submitResp.code());
            if (decision == SubmitDecision.SYNCED) return SyncOutcome.synced();
            if (decision == SubmitDecision.RESET_SESSION) {
                Log.w(TAG, "Remote session " + remoteSessionId + " expired/not found (404), resetting for "
                        + item.localAttemptId);
                return SyncOutcome.resetSession();
            }
            if (decision == SubmitDecision.DEAD_LETTER) {
                return deadLetterOrPending(context, item, "submitResult HTTP " + submitResp.code(), remoteSessionId);
            }
            return SyncOutcome.pending(remoteSessionId);
        } catch (IOException e) {
            Log.w(TAG, "syncOne network/io failed", e);
            return SyncOutcome.pending(item.remoteSessionId);
        }
    }

    private SyncOutcome deadLetterOrPending(Context context, QueueItem item, String reason, Long sessionId) {
        return moveToDeadLetterSync(context, item, reason)
                ? SyncOutcome.synced()
                : SyncOutcome.pending(sessionId);
    }

    boolean moveToDeadLetterSync(Context context, QueueItem item, String reason) {
        Log.e(TAG, "Moving offline attempt " + item.localAttemptId + " to dead-letter queue: " + reason);
        synchronized (fileLock) {
            List<QueueItem> dlq = loadDeadLetterSync(context);
            for (QueueItem existing : dlq) {
                if (Objects.equals(existing.localAttemptId, item.localAttemptId)) return true;
            }
            dlq.add(item);
            return deadLetterStore.saveList(context, keyProvider.getKeyBytes(context), dlq);
        }
    }

    public List<QueueItem> loadDeadLetterSync(Context context) {
        return deadLetterStore.loadList(context, keyProvider.getKeyBytes(context), QUEUE_LIST_TYPE);
    }

    boolean isUnrecoverableClientError(int code) {
        return OfflineSyncPolicy.isUnrecoverableClientError(code);
    }

    List<QueueItem> loadQueueSync(Context context) {
        return queueStore.loadList(context, keyProvider.getKeyBytes(context), QUEUE_LIST_TYPE);
    }

    private static List<ClientSubmitRequest.AnswerItem> toClientAnswers(List<Answer> answers) {
        List<ClientSubmitRequest.AnswerItem> result = new ArrayList<>();
        if (answers == null) return result;
        for (Answer a : answers) {
            result.add(new ClientSubmitRequest.AnswerItem(
                    a.questionId, a.selectedOptionId, a.questionOrder, a.bookmarked, a.answerPayload));
        }
        return result;
    }

    public static QueueItem item(
            long examId, Double score, Integer correctCount,
            int totalQuestions, int timeSpentSeconds, List<Answer> answers) {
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
            long questionId, Long selectedOptionId, Integer questionOrder,
            boolean bookmarked, Map<String, Object> answerPayload) {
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
        @SerializedName("localAttemptId") String localAttemptId;
        @SerializedName("remoteSessionId") Long remoteSessionId;
        @SerializedName("examId") long examId;
        @SerializedName("score") Double score;
        @SerializedName("correctCount") Integer correctCount;
        @SerializedName("totalQuestions") int totalQuestions;
        @SerializedName("timeSpentSeconds") int timeSpentSeconds;
        @SerializedName("resetAttempts") int resetAttempts;
        @SerializedName("answers") List<Answer> answers;
    }

    @Keep
    public static class Answer {
        @SerializedName("questionId") long questionId;
        @SerializedName("selectedOptionId") Long selectedOptionId;
        @SerializedName("questionOrder") Integer questionOrder;
        @SerializedName("bookmarked") boolean bookmarked;
        @SerializedName("answerPayload") Map<String, Object> answerPayload;
    }
}
