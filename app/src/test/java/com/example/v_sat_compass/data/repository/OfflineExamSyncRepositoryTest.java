package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.content.ContextWrapper;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class OfflineExamSyncRepositoryTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private File fakeFilesDir;
    private Context fakeContext;
    private OfflineExamSyncRepository repository;

    @Before
    public void setUp() throws Exception {
        fakeFilesDir = tempFolder.newFolder("files");
        fakeContext = new ContextWrapper(null) {
            @Override
            public File getFilesDir() {
                return fakeFilesDir;
            }

            @Override
            public Context getApplicationContext() {
                return this;
            }
        };
        byte[] testKey = new byte[32];
        java.util.Arrays.fill(testKey, (byte) 0x5A);
        repository = new OfflineExamSyncRepository(null, ctx -> testKey);
    }

    @Test
    public void unrecoverableClientError_classification_protectsStudentOfflineData() {
        // Non-retryable 4xx go to DLQ (all 4xx except 401, 403, 408, 429)
        assertTrue(repository.isUnrecoverableClientError(422));
        assertTrue(repository.isUnrecoverableClientError(400));
        assertTrue(repository.isUnrecoverableClientError(404));

        // Auth, timeout, and rate-limit errors MUST remain pending for retry
        assertFalse(repository.isUnrecoverableClientError(401));
        assertFalse(repository.isUnrecoverableClientError(403));
        assertFalse(repository.isUnrecoverableClientError(408));
        assertFalse(repository.isUnrecoverableClientError(429));

        // 5xx server errors MUST NOT be dropped
        assertFalse(repository.isUnrecoverableClientError(500));
        assertFalse(repository.isUnrecoverableClientError(503));
    }

    @Test
    public void loadQueueSync_corruptJson_quarantinesFileAndStartsFresh() throws Exception {
        File queueFile = new File(fakeFilesDir, "offline_exam_result_queue.json");
        try (java.io.FileWriter writer = new java.io.FileWriter(queueFile)) {
            writer.write("{corrupt-json-content");
        }
        assertTrue(queueFile.exists());

        List<OfflineExamSyncRepository.QueueItem> loaded = repository.loadQueueSync(fakeContext);
        assertTrue(loaded.isEmpty());
        assertFalse("Original corrupt queue file must be moved away", queueFile.exists());

        File[] quarantined = fakeFilesDir.listFiles((dir, name) ->
                name.startsWith("offline_exam_result_queue.json.corrupt-"));
        assertNotNull(quarantined);
        assertEquals(1, quarantined.length);
    }

    @Test
    public void deadLetterQueue_savesAndLoadsSafely_withoutLosingData() {
        OfflineExamSyncRepository.QueueItem item = OfflineExamSyncRepository.item(
                101L,
                80.0,
                20,
                25,
                1800,
                Collections.singletonList(OfflineExamSyncRepository.answer(1001L, 5001L, 1, false))
        );

        boolean moved = repository.moveToDeadLetterSync(fakeContext, item, "Test fatal 422");
        assertTrue("DLQ write must succeed", moved);

        List<OfflineExamSyncRepository.QueueItem> dlq = repository.loadDeadLetterSync(fakeContext);
        assertEquals(1, dlq.size());
        assertEquals(item.localAttemptId, dlq.get(0).localAttemptId);
        assertEquals(101L, dlq.get(0).examId);
    }

    @Test
    public void syncPendingSync_whenOffline_returnsFalseSafely() {
        boolean synced = repository.syncPendingSync(fakeContext);
        assertFalse("When offline, syncPendingSync must return false without attempting network calls", synced);
    }

    @Test
    public void deadLetterQueue_preservesPendingScoreAndAnswerPayload() {
        java.util.Map<String, Object> tfPayload = new java.util.HashMap<>();
        tfPayload.put("a", true);
        tfPayload.put("b", false);

        OfflineExamSyncRepository.QueueItem item = OfflineExamSyncRepository.item(
                202L,
                null,
                null,
                25,
                900,
                Collections.singletonList(
                        OfflineExamSyncRepository.answer(2001L, 7001L, 1, true, tfPayload)));

        assertTrue(repository.moveToDeadLetterSync(fakeContext, item, "Preserve payload"));
        List<OfflineExamSyncRepository.QueueItem> dlq = repository.loadDeadLetterSync(fakeContext);
        assertEquals(1, dlq.size());
        assertNull(dlq.get(0).score);
        assertNull(dlq.get(0).correctCount);
        assertNotNull(dlq.get(0).answers);
        assertEquals(1, dlq.get(0).answers.size());
        assertNotNull(dlq.get(0).answers.get(0).answerPayload);
        assertEquals(Boolean.TRUE, dlq.get(0).answers.get(0).answerPayload.get("a"));
        assertEquals(Boolean.FALSE, dlq.get(0).answers.get(0).answerPayload.get("b"));
    }

    @Test
    public void queueItemAndAnswer_haveSerializedNameAnnotationsAndStableJsonContractForR8Safety() {
        // @Keep uses RetentionPolicy.CLASS (read by R8 at build time); verify runtime @SerializedName on every field
        for (java.lang.reflect.Field field : OfflineExamSyncRepository.QueueItem.class.getDeclaredFields()) {
            if (field.isSynthetic()) continue;
            com.google.gson.annotations.SerializedName ann =
                    field.getAnnotation(com.google.gson.annotations.SerializedName.class);
            assertNotNull("QueueItem." + field.getName() + " must have @SerializedName", ann);
            assertEquals(field.getName(), ann.value());
        }
        for (java.lang.reflect.Field field : OfflineExamSyncRepository.Answer.class.getDeclaredFields()) {
            if (field.isSynthetic()) continue;
            com.google.gson.annotations.SerializedName ann =
                    field.getAnnotation(com.google.gson.annotations.SerializedName.class);
            assertNotNull("Answer." + field.getName() + " must have @SerializedName", ann);
            assertEquals(field.getName(), ann.value());
        }

        java.util.Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("value", "42.5");
        OfflineExamSyncRepository.QueueItem item = OfflineExamSyncRepository.item(
                303L, 85.0, 17, 20, 1200,
                Collections.singletonList(OfflineExamSyncRepository.answer(9001L, 4001L, 1, true, payload)));

        com.google.gson.Gson gson = new com.google.gson.Gson();
        String json = gson.toJson(item);
        assertTrue(json.contains("\"localAttemptId\""));
        assertTrue(json.contains("\"examId\":303"));
        assertTrue(json.contains("\"questionId\":9001"));
        assertTrue(json.contains("\"answerPayload\":{\"value\":\"42.5\"}"));

        OfflineExamSyncRepository.QueueItem parsed = gson.fromJson(json, OfflineExamSyncRepository.QueueItem.class);
        assertEquals(item.localAttemptId, parsed.localAttemptId);
        assertEquals(303L, parsed.examId);
        assertEquals(1, parsed.answers.size());
        assertEquals("42.5", parsed.answers.get(0).answerPayload.get("value"));
    }

    @Test
    public void deadLetterQueue_isEncryptedOnDisk_andRejectsCorruptCiphertext() throws Exception {
        OfflineExamSyncRepository.QueueItem item = OfflineExamSyncRepository.item(
                777L, 95.0, 19, 20, 1000,
                Collections.singletonList(OfflineExamSyncRepository.answer(8001L, 3001L, 1, false)));

        assertTrue(repository.moveToDeadLetterSync(fakeContext, item, "Encrypt at rest check"));

        File dlqFile = new File(fakeFilesDir, "offline_exam_dead_letter_queue.json");
        assertTrue(dlqFile.exists());
        byte[] rawBytes = java.nio.file.Files.readAllBytes(dlqFile.toPath());
        String rawText = new String(rawBytes, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("Encrypted file must start with VSATQ1 magic header", rawText.startsWith("VSATQ1"));
        assertFalse("On-disk file must not expose plaintext examId JSON", rawText.contains("\"examId\":777"));

        List<OfflineExamSyncRepository.QueueItem> loaded = repository.loadDeadLetterSync(fakeContext);
        assertEquals(1, loaded.size());
        assertEquals(777L, loaded.get(0).examId);

        // Verify truncated encrypted queue file is safely quarantined
        File queueFile = new File(fakeFilesDir, "offline_exam_result_queue.json");
        java.nio.file.Files.write(queueFile.toPath(), "VSATQ1short".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(repository.loadQueueSync(fakeContext).isEmpty());
        assertFalse(queueFile.exists());
    }
}
