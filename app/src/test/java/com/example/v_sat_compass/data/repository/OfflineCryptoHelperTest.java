package com.example.v_sat_compass.data.repository;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.SharedPreferences;

import com.example.v_sat_compass.util.SecurePreferencesHelper;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.crypto.AEADBadTagException;

public class OfflineCryptoHelperTest {

    private static final byte[] MAGIC_BUNDLE_V2 = new byte[]{'V', 'S', 'A', 'T', 0x02};
    private static final byte[] MAGIC_QUEUE_V1 = new byte[]{'V', 'S', 'A', 'T', 'Q', '1'};

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @After
    public void tearDown() {
        SecurePreferencesHelper.setOverrideForTest(null);
    }

    @Test
    public void encryptDecrypt_roundTripWith5ByteBundleMagicHeader() throws Exception {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] plain = "{\"examId\":101,\"title\":\"Đề thi thử Toán V-SAT 2026\"}"
                .getBytes(StandardCharsets.UTF_8);

        byte[] encrypted = OfflineCryptoHelper.encrypt(plain, key, MAGIC_BUNDLE_V2);

        assertTrue(OfflineCryptoHelper.hasMagicHeader(encrypted, MAGIC_BUNDLE_V2));
        assertEquals(MAGIC_BUNDLE_V2.length
                + OfflineCryptoHelper.GCM_IV_LENGTH_BYTES
                + plain.length
                + OfflineCryptoHelper.GCM_TAG_BYTES, encrypted.length);

        byte[] decrypted = OfflineCryptoHelper.decrypt(encrypted, key, MAGIC_BUNDLE_V2);
        assertArrayEquals(plain, decrypted);
    }

    @Test
    public void encryptDecrypt_roundTripWith6ByteQueueMagicHeader() throws Exception {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] plain = "[{\"localAttemptId\":\"123-45\",\"score\":125.5}]"
                .getBytes(StandardCharsets.UTF_8);

        byte[] encrypted = OfflineCryptoHelper.encrypt(plain, key, MAGIC_QUEUE_V1);

        assertTrue(OfflineCryptoHelper.hasMagicHeader(encrypted, MAGIC_QUEUE_V1));
        assertFalse(OfflineCryptoHelper.hasMagicHeader(encrypted, MAGIC_BUNDLE_V2));

        byte[] decrypted = OfflineCryptoHelper.decrypt(encrypted, key, MAGIC_QUEUE_V1);
        assertArrayEquals(plain, decrypted);
    }

    @Test
    public void encrypt_usesFreshRandomIvOnEachCall() throws Exception {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] plain = "same plaintext payload".getBytes(StandardCharsets.UTF_8);

        byte[] first = OfflineCryptoHelper.encrypt(plain, key, MAGIC_BUNDLE_V2);
        byte[] second = OfflineCryptoHelper.encrypt(plain, key, MAGIC_BUNDLE_V2);

        assertFalse("Encrypting same plaintext twice must generate distinct IVs/ciphertexts",
                Arrays.equals(first, second));
        assertArrayEquals(plain, OfflineCryptoHelper.decrypt(first, key, MAGIC_BUNDLE_V2));
        assertArrayEquals(plain, OfflineCryptoHelper.decrypt(second, key, MAGIC_BUNDLE_V2));
    }

    @Test
    public void encryptDecrypt_handlesNullAndEmptyPayloads() throws Exception {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();

        assertArrayEquals(new byte[0], OfflineCryptoHelper.encrypt(null, key, MAGIC_BUNDLE_V2));
        assertArrayEquals(new byte[0], OfflineCryptoHelper.decrypt(null, key, MAGIC_BUNDLE_V2));
        assertArrayEquals(new byte[0], OfflineCryptoHelper.decrypt(new byte[0], key, MAGIC_BUNDLE_V2));

        byte[] encryptedEmpty = OfflineCryptoHelper.encrypt(new byte[0], key, MAGIC_QUEUE_V1);
        assertTrue(OfflineCryptoHelper.hasMagicHeader(encryptedEmpty, MAGIC_QUEUE_V1));
        assertArrayEquals(new byte[0], OfflineCryptoHelper.decrypt(encryptedEmpty, key, MAGIC_QUEUE_V1));
    }

    @Test(expected = AEADBadTagException.class)
    public void decrypt_tamperedCiphertext_throwsAEADBadTagException() throws Exception {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] encrypted = OfflineCryptoHelper.encrypt(
                "sensitive exam payload".getBytes(StandardCharsets.UTF_8), key, MAGIC_BUNDLE_V2);

        // Flip a bit in the ciphertext / auth tag
        encrypted[encrypted.length - 1] ^= 0x01;
        OfflineCryptoHelper.decrypt(encrypted, key, MAGIC_BUNDLE_V2);
    }

    @Test(expected = AEADBadTagException.class)
    public void decrypt_tamperedIv_throwsAEADBadTagException() throws Exception {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] encrypted = OfflineCryptoHelper.encrypt(
                "sensitive queue payload".getBytes(StandardCharsets.UTF_8), key, MAGIC_QUEUE_V1);

        // Flip a bit in the 12-byte GCM IV
        encrypted[MAGIC_QUEUE_V1.length] ^= (byte) 0x80;
        OfflineCryptoHelper.decrypt(encrypted, key, MAGIC_QUEUE_V1);
    }

    @Test(expected = AEADBadTagException.class)
    public void decrypt_wrongKey_throwsAEADBadTagException() throws Exception {
        byte[] key1 = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] key2 = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] encrypted = OfflineCryptoHelper.encrypt(
                "secret bundle".getBytes(StandardCharsets.UTF_8), key1, MAGIC_BUNDLE_V2);

        OfflineCryptoHelper.decrypt(encrypted, key2, MAGIC_BUNDLE_V2);
    }

    @Test
    public void decrypt_wrongMagicHeader_throwsIOException() throws Exception {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] encryptedWithBundleHeader = OfflineCryptoHelper.encrypt(
                "data".getBytes(StandardCharsets.UTF_8), key, MAGIC_BUNDLE_V2);

        try {
            OfflineCryptoHelper.decrypt(encryptedWithBundleHeader, key, MAGIC_QUEUE_V1);
            fail("Expected IOException for mismatched magic header");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("magic header"));
        }
    }

    @Test
    public void decrypt_truncatedPayload_throwsIOException() throws GeneralSecurityException {
        byte[] key = OfflineCryptoHelper.generateRandomKeyBytes();
        // Valid 5-byte magic header + only 10 bytes (< 12 IV + 16 GCM tag)
        byte[] truncated = new byte[MAGIC_BUNDLE_V2.length + 10];
        System.arraycopy(MAGIC_BUNDLE_V2, 0, truncated, 0, MAGIC_BUNDLE_V2.length);

        try {
            OfflineCryptoHelper.decrypt(truncated, key, MAGIC_BUNDLE_V2);
            fail("Expected IOException for truncated AES-GCM payload");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("truncated"));
        }
    }

    @Test
    public void hasMagicHeader_validatesPrefixLengthAndNullSafety() {
        assertFalse(OfflineCryptoHelper.hasMagicHeader(null, MAGIC_BUNDLE_V2));
        assertFalse(OfflineCryptoHelper.hasMagicHeader(MAGIC_BUNDLE_V2, null));
        assertFalse(OfflineCryptoHelper.hasMagicHeader(new byte[]{'V', 'S'}, MAGIC_BUNDLE_V2));
        assertTrue(OfflineCryptoHelper.hasMagicHeader(new byte[]{'V', 'S', 'A', 'T', 0x02, 0x00}, MAGIC_BUNDLE_V2));
        assertFalse(OfflineCryptoHelper.hasMagicHeader(new byte[]{'V', 'S', 'A', 'T', 0x01, 0x00}, MAGIC_BUNDLE_V2));
    }

    @Test
    public void generateRandomKeyBytes_returns32ByteDistinctKeys() {
        byte[] k1 = OfflineCryptoHelper.generateRandomKeyBytes();
        byte[] k2 = OfflineCryptoHelper.generateRandomKeyBytes();

        assertEquals(OfflineCryptoHelper.AES_KEY_SIZE_BYTES, k1.length);
        assertEquals(OfflineCryptoHelper.AES_KEY_SIZE_BYTES, k2.length);
        assertFalse(Arrays.equals(k1, k2));
    }

    @Test
    public void loadOrCreateAesKey_persistsAndReusesKeyAcrossCalls() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        SecurePreferencesHelper.setOverrideForTest(prefs);

        byte[] created = OfflineCryptoHelper.loadOrCreateAesKey(null, "test_aes_key");
        assertEquals(OfflineCryptoHelper.AES_KEY_SIZE_BYTES, created.length);

        byte[] reloaded = OfflineCryptoHelper.loadOrCreateAesKey(null, "test_aes_key");
        assertArrayEquals(created, reloaded);

        // Distinct prefKey yields distinct key
        byte[] otherKey = OfflineCryptoHelper.loadOrCreateAesKey(null, "other_aes_key");
        assertFalse(Arrays.equals(created, otherKey));
    }

    @Test
    public void writeAtomically_createsParentDirsWritesAndReplacesTargetWithoutTmpLeftover()
            throws IOException {
        File nestedDir = new File(tempFolder.getRoot(), "nested/offline_store");
        File target = new File(nestedDir, "exam_10.vsat");
        byte[] v1 = "version-1-encrypted-bytes".getBytes(StandardCharsets.UTF_8);

        OfflineCryptoHelper.writeAtomically(target, v1);

        assertTrue(target.exists());
        assertArrayEquals(v1, OfflineCryptoHelper.readAllBytes(target));
        assertFalse(new File(nestedDir, "exam_10.vsat.tmp").exists());

        // Overwrite existing target cleanly
        byte[] v2 = "version-2-replacement-content".getBytes(StandardCharsets.UTF_8);
        OfflineCryptoHelper.writeAtomically(target, v2);

        assertArrayEquals(v2, OfflineCryptoHelper.readAllBytes(target));
        assertFalse(new File(nestedDir, "exam_10.vsat.tmp").exists());
    }

    private static final class InMemoryPrefs implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(values); }
        @Override public String getString(String key, String defValue) {
            Object v = values.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Override public Set<String> getStringSet(String key, Set<String> defValues) { return defValues; }
        @Override public int getInt(String key, int defValue) { return defValue; }
        @Override public long getLong(String key, long defValue) { return defValue; }
        @Override public float getFloat(String key, float defValue) { return defValue; }
        @Override public boolean getBoolean(String key, boolean defValue) { return defValue; }
        @Override public boolean contains(String key) { return values.containsKey(key); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

        @Override
        public Editor edit() {
            return new Editor() {
                @Override public Editor putString(String key, String value) { values.put(key, value); return this; }
                @Override public Editor putStringSet(String key, Set<String> v) { return this; }
                @Override public Editor putInt(String key, int v) { return this; }
                @Override public Editor putLong(String key, long v) { return this; }
                @Override public Editor putFloat(String key, float v) { return this; }
                @Override public Editor putBoolean(String key, boolean v) { return this; }
                @Override public Editor remove(String key) { values.remove(key); return this; }
                @Override public Editor clear() { values.clear(); return this; }
                @Override public boolean commit() { return true; }
                @Override public void apply() {}
            };
        }
    }
}
