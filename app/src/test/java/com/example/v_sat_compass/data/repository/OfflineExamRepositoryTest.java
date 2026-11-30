package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.content.ContextWrapper;

import com.example.v_sat_compass.data.model.OfflineExamBundle;
import com.example.v_sat_compass.data.model.Question;
import com.google.gson.Gson;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.concurrent.Executors;

import static org.junit.Assert.*;

public class OfflineExamRepositoryTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private File fakeFilesDir;
    private File fakeCacheDir;
    private Context fakeContext;
    private OfflineExamRepository repository;
    private final Gson gson = new Gson();
    private byte[] testKeyBytes;

    @Before
    public void setUp() throws Exception {
        fakeFilesDir = tempFolder.newFolder("files");
        fakeCacheDir = tempFolder.newFolder("cache");
        testKeyBytes = new byte[32];
        new SecureRandom().nextBytes(testKeyBytes);
        fakeContext = new ContextWrapper(null) {
            @Override
            public File getFilesDir() {
                return fakeFilesDir;
            }

            @Override
            public File getCacheDir() {
                return fakeCacheDir;
            }

            @Override
            public Context getApplicationContext() {
                return this;
            }
        };
        repository = new OfflineExamRepository(
                Executors.newSingleThreadExecutor(),
                null,
                gson,
                ctx -> testKeyBytes
        );
    }

    private OfflineExamBundle createMockBundle(long examId, String title) {
        String json = "{\n" +
                "  \"id\": " + examId + ",\n" +
                "  \"examCode\": \"VSAT_MATH_2026\",\n" +
                "  \"title\": \"" + title + "\",\n" +
                "  \"questionCount\": 2,\n" +
                "  \"durationMinutes\": 60,\n" +
                "  \"questions\": [\n" +
                "    {\n" +
                "      \"id\": 1001,\n" +
                "      \"questionCode\": \"MATH_01\",\n" +
                "      \"questionText\": \"Gia tri cua x la bao nhieu?\",\n" +
                "      \"questionType\": \"SINGLE_CHOICE\",\n" +
                "      \"maxRawScore\": 6.0,\n" +
                "      \"options\": [\n" +
                "        {\n" +
                "          \"id\": 5001,\n" +
                "          \"optionLabel\": \"A\",\n" +
                "          \"optionText\": \"10\",\n" +
                "          \"displayOrder\": 1\n" +
                "        }\n" +
                "      ]\n" +
                "    },\n" +
                "    {\n" +
                "      \"id\": 1002,\n" +
                "      \"questionCode\": \"MATH_MATCH_01\",\n" +
                "      \"questionText\": \"Noi cot trai voi cot phai\",\n" +
                "      \"questionType\": \"MATCHING\",\n" +
                "      \"maxRawScore\": 6.0,\n" +
                "      \"matchingChoices\": [\n" +
                "        {\"key\": \"A\", \"text\": \"Ve phai A\"},\n" +
                "        {\"key\": \"B\", \"text\": \"Ve phai B\"}\n" +
                "      ],\n" +
                "      \"options\": [\n" +
                "        {\"id\": 5002, \"optionLabel\": \"1\", \"optionText\": \"Ve trai 1\", \"displayOrder\": 1}\n" +
                "      ]\n" +
                "    }\n" +
                "  ]\n" +
                "}";
        return gson.fromJson(json, OfflineExamBundle.class);
    }

    @Test
    public void saveBundle_encryptsWithAesGcm_andLoadsCorrectly() throws Exception {
        long examId = 101L;
        OfflineExamBundle bundle = createMockBundle(examId, "De thi thu V-SAT 2026");

        // 1. Save bundle
        repository.saveBundle(fakeContext, examId, bundle);

        // 2. Check file exists and has AES-GCM header
        File file = repository.bundleFile(fakeContext, examId);
        assertTrue("Bundle file must exist", file.exists());

        byte[] rawBytes = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int read = fis.read(rawBytes);
            assertEquals(file.length(), read);
        }

        // Header check: 'V', 'S', 'A', 'T', 0x02
        assertEquals('V', (char) rawBytes[0]);
        assertEquals('S', (char) rawBytes[1]);
        assertEquals('A', (char) rawBytes[2]);
        assertEquals('T', (char) rawBytes[3]);
        assertEquals(0x02, rawBytes[4]);

        // Verify content is encrypted (does not contain plaintext question)
        String rawString = new String(rawBytes, StandardCharsets.UTF_8);
        assertFalse("Ciphertext must not contain plaintext string", rawString.contains("MATH_01"));

        // 3. Load bundle
        OfflineExamBundle loaded = repository.loadBundle(fakeContext, examId);
        assertNotNull("Loaded bundle must not be null", loaded);
        assertEquals(examId, (long) loaded.getId());
        assertEquals("De thi thu V-SAT 2026", loaded.getTitle());
        assertEquals(2, (int) loaded.getQuestionCount());
        assertEquals(60, (int) loaded.getDurationMinutes());

        // 4. Load question and question ids
        List<Long> ids = repository.loadQuestionIds(fakeContext, examId);
        assertEquals(2, ids.size());
        assertEquals(1001L, (long) ids.get(0));
        assertEquals(1002L, (long) ids.get(1));

        Question question = repository.loadQuestion(fakeContext, examId, 1001L);
        assertNotNull(question);
        assertEquals("MATH_01", question.getQuestionCode());
        assertEquals("Gia tri cua x la bao nhieu?", question.getQuestionText());
        assertNull("Key-free bundle must omit explanation", question.getExplanation());
        assertEquals(Double.valueOf(6.0), question.getMaxRawScore());
        assertNotNull(question.getOptions());
        assertEquals(1, question.getOptions().size());
        assertEquals("10", question.getOptions().get(0).getOptionText());

        Question matching = repository.loadQuestion(fakeContext, examId, 1002L);
        assertNotNull(matching);
        assertEquals("MATCHING", matching.getQuestionType());
        assertNotNull(matching.getMatchingChoices());
        assertEquals(2, matching.getMatchingChoices().size());
        assertEquals("A", matching.getMatchingChoices().get(0).getKey());
        assertEquals("Ve phai A", matching.getMatchingChoices().get(0).getText());
    }

    @Test
    public void loadBundle_legacyXorMaskedFile_isRejected() throws Exception {
        long examId = 202L;
        OfflineExamBundle bundle = createMockBundle(examId, "Legacy XOR De Thi");

        String json = gson.toJson(bundle);
        byte[] rawJsonBytes = json.getBytes(StandardCharsets.UTF_8);
        byte[] xorBytes = new byte[rawJsonBytes.length];
        for (int i = 0; i < rawJsonBytes.length; i++) {
            xorBytes[i] = (byte) (rawJsonBytes[i] ^ 0x5A);
        }

        File dir = new File(fakeFilesDir, "offline_exams");
        assertTrue(dir.mkdirs() || dir.exists());
        File legacyFile = new File(dir, examId + ".vsat");
        try (FileOutputStream fos = new FileOutputStream(legacyFile)) {
            fos.write(xorBytes);
        }

        OfflineExamBundle loaded = repository.loadBundle(fakeContext, examId);
        assertNull("Legacy XOR bundle must be rejected for security", loaded);
    }

    @Test
    public void saveBundle_stripsAnswerKeysAndExplanations() throws Exception {
        long examId = 250L;
        String jsonWithAnswers = "{\n" +
                "  \"id\": 250,\n" +
                "  \"title\": \"Sec Test\",\n" +
                "  \"questions\": [{\n" +
                "    \"id\": 10,\n" +
                "    \"questionText\": \"1+1?\",\n" +
                "    \"questionType\": \"SINGLE_CHOICE\",\n" +
                "    \"explanation\": \"SECRET_EXP\",\n" +
                "    \"correctAnswer\": \"2\",\n" +
                "    \"correctOptionIds\": [101],\n" +
                "    \"options\": [{\"id\": 101, \"optionLabel\": \"A\", \"optionText\": \"2\", \"isCorrect\": true}]\n" +
                "  }]\n" +
                "}";
        OfflineExamBundle bundle = gson.fromJson(jsonWithAnswers, OfflineExamBundle.class);
        repository.saveBundle(fakeContext, examId, bundle);

        OfflineExamBundle loaded = repository.loadBundle(fakeContext, examId);
        assertNotNull(loaded);
        assertNull(loaded.getQuestions().get(0).getExplanation());
        assertNull(loaded.getQuestions().get(0).getCorrectOptionIds());
        assertNull(loaded.getQuestions().get(0).getOptions().get(0).getIsCorrect());
    }

    @Test
    public void clearDecryptedAudioCache_removesTempMp3Files() throws Exception {
        long examId = 710L;
        repository.saveEncryptedAudio(fakeContext, examId, 71L, "MP3_BYTES".getBytes(StandardCharsets.UTF_8));
        File decrypted = repository.getDecryptedAudioFile(fakeContext, examId, 71L);
        assertNotNull(decrypted);
        assertTrue(decrypted.exists());

        repository.clearDecryptedAudioCache(fakeContext, examId);
        assertFalse("Decrypted mp3 cache must be wiped", decrypted.exists());
    }

    @Test
    public void isDownloaded_and_deleteExam_workAsExpected() throws Exception {
        long examId = 303L;
        OfflineExamBundle bundle = createMockBundle(examId, "De Thi Xoa");

        assertFalse(repository.isDownloaded(fakeContext, examId));

        repository.saveBundle(fakeContext, examId, bundle);
        assertTrue(repository.isDownloaded(fakeContext, examId));

        boolean deleted = repository.deleteExam(fakeContext, examId);
        assertTrue(deleted);
        assertFalse(repository.isDownloaded(fakeContext, examId));
    }

    @Test
    public void loadBundle_tamperedCiphertext_returnsNullSafely() throws Exception {
        long examId = 404L;
        OfflineExamBundle bundle = createMockBundle(examId, "Tamper Test");
        repository.saveBundle(fakeContext, examId, bundle);

        File file = repository.bundleFile(fakeContext, examId);
        byte[] bytes = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            fis.read(bytes);
        }

        // Tamper 1 byte in the ciphertext portion (after 5-byte magic + 12-byte IV)
        bytes[20] ^= (byte) 0xFF;
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(bytes);
        }

        OfflineExamBundle loaded = repository.loadBundle(fakeContext, examId);
        assertNull("Tampered bundle must fail GCM auth and return null", loaded);
    }

    @Test
    public void loadBundle_shortOrCorruptFile_returnsNullSafely() throws Exception {
        long examId = 505L;
        File dir = new File(fakeFilesDir, "offline_exams");
        assertTrue(dir.mkdirs() || dir.exists());
        File shortFile = new File(dir, examId + ".vsat");
        try (FileOutputStream fos = new FileOutputStream(shortFile)) {
            fos.write(new byte[]{1, 2, 3, 4, 5});
        }

        OfflineExamBundle loaded = repository.loadBundle(fakeContext, examId);
        assertNull("Short/corrupted file must return null without crashing", loaded);
    }

    @Test
    public void loadBundle_truncatedHeader_returnsNullSafely() throws Exception {
        long examId = 606L;
        File dir = new File(fakeFilesDir, "offline_exams");
        assertTrue(dir.mkdirs() || dir.exists());
        File truncFile = new File(dir, examId + ".vsat");
        try (FileOutputStream fos = new FileOutputStream(truncFile)) {
            fos.write(new byte[]{'V', 'S', 'A', 'T', 0x02, 1, 2, 3});
        }

        OfflineExamBundle loaded = repository.loadBundle(fakeContext, examId);
        assertNull("Truncated AES-GCM bundle must throw IOException and return null safely", loaded);
    }

    @Test
    public void saveEncryptedAudio_encryptsWithAesGcm_and_getDecryptedAudioFile_returnsOriginalBytes() throws Exception {
        long examId = 707L;
        long groupId = 77L;
        byte[] originalBytes = "AUDIO_RAW_PCM_OR_MP3_STREAM_2026".getBytes(StandardCharsets.UTF_8);

        File vsaFile = repository.saveEncryptedAudio(fakeContext, examId, groupId, originalBytes);
        assertNotNull(vsaFile);
        assertTrue("VSA audio file must exist", vsaFile.exists());
        assertTrue("File name must end with .vsa", vsaFile.getName().endsWith(".vsa"));

        byte[] rawBytes = new byte[(int) vsaFile.length()];
        try (FileInputStream fis = new FileInputStream(vsaFile)) {
            int read = fis.read(rawBytes);
            assertEquals(vsaFile.length(), read);
        }

        // Header check: 'V', 'S', 'A', 'T', 0x02
        assertEquals('V', (char) rawBytes[0]);
        assertEquals('S', (char) rawBytes[1]);
        assertEquals('A', (char) rawBytes[2]);
        assertEquals('T', (char) rawBytes[3]);
        assertEquals(0x02, rawBytes[4]);

        String rawString = new String(rawBytes, StandardCharsets.UTF_8);
        assertFalse("Ciphertext must not contain plaintext audio string", rawString.contains("AUDIO_RAW_PCM_OR_MP3_STREAM_2026"));

        File decrypted = repository.getDecryptedAudioFile(fakeContext, examId, groupId);
        assertNotNull("Decrypted audio file must not be null", decrypted);
        assertTrue("Decrypted audio file must exist", decrypted.exists());

        byte[] decryptedBytes = new byte[(int) decrypted.length()];
        try (FileInputStream fis = new FileInputStream(decrypted)) {
            int read = fis.read(decryptedBytes);
            assertEquals(decrypted.length(), read);
        }
        assertArrayEquals("Decrypted bytes must match original plaintext", originalBytes, decryptedBytes);
    }

    @Test
    public void getDecryptedAudioFile_fileNotExists_or_tampered_returnsNull() throws Exception {
        // 1. File does not exist
        assertNull(repository.getDecryptedAudioFile(fakeContext, 808L, 88L));

        // 2. Tampered .vsa file
        long examId = 809L;
        long groupId = 89L;
        byte[] originalBytes = "TAMPER_AUDIO_DATA_TEST".getBytes(StandardCharsets.UTF_8);
        File vsaFile = repository.saveEncryptedAudio(fakeContext, examId, groupId, originalBytes);

        byte[] rawBytes = new byte[(int) vsaFile.length()];
        try (FileInputStream fis = new FileInputStream(vsaFile)) {
            fis.read(rawBytes);
        }
        rawBytes[20] ^= (byte) 0xFF;
        try (FileOutputStream fos = new FileOutputStream(vsaFile)) {
            fos.write(rawBytes);
        }

        File decrypted = repository.getDecryptedAudioFile(fakeContext, examId, groupId);
        assertNull("Tampered .vsa file must fail GCM verification and return null", decrypted);
    }

    @Test
    public void deleteExam_deletesBundleAndAudioDirectory() throws Exception {
        long examId = 910L;
        OfflineExamBundle bundle = createMockBundle(examId, "De Thi Xoa Kem Audio");
        repository.saveBundle(fakeContext, examId, bundle);
        repository.saveEncryptedAudio(fakeContext, examId, 91L, "AUDIO_SAMPLE".getBytes(StandardCharsets.UTF_8));

        File bundleFile = repository.bundleFile(fakeContext, examId);
        File audioDir = new File(fakeFilesDir, "offline_exams/audio/" + examId);
        File audioFile = new File(audioDir, "91.vsa");

        assertTrue("Bundle file must exist before delete", bundleFile.exists());
        assertTrue("Audio dir must exist before delete", audioDir.exists());
        assertTrue("Audio file must exist before delete", audioFile.exists());

        boolean deleted = repository.deleteExam(fakeContext, examId);
        assertTrue(deleted);
        assertFalse("Bundle file must be deleted", bundleFile.exists());
        assertFalse("Audio file must be deleted", audioFile.exists());
        assertFalse("Audio dir must be deleted", audioDir.exists());
    }
}
